package com.pcmp.strongdata.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.cookie.BasicCookieStore;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Strongdata OA（pm.strongdata.com.cn）接口客户端。
 *
 * <p>已从前端 JS 逆向确认：登录接口为 POST /system/userInfo/userLogin，请求体为
 * {userAccount, userPassword}，查询/导出接口位于 /system/bpApprovalT/*。</p>
 */
public class StrongdataApiClient implements AutoCloseable {
  private static final Logger log = LoggerFactory.getLogger(StrongdataApiClient.class);

  private final String baseUrl;
  private final String userAgent;
  private final ObjectMapper om = new ObjectMapper();
  private final BasicCookieStore cookieStore = new BasicCookieStore();
  private final CloseableHttpClient http;
  /** 登录后从返回体拿到的 token，后续接口调用需要通过 X-Token 透传。 */
  private volatile String xToken;

  public StrongdataApiClient(String baseUrl, String userAgent, Duration timeout) {
    this.baseUrl = Objects.requireNonNull(baseUrl);
    this.userAgent = userAgent == null ? "pcmp-strongdata-crawler" : userAgent;

    var t = Timeout.ofMilliseconds(timeout.toMillis());
    var requestConfig = RequestConfig.custom()
        .setResponseTimeout(t)
        .setConnectTimeout(t)
        .build();

    this.http = HttpClients.custom()
        .setDefaultCookieStore(cookieStore)
        .setDefaultRequestConfig(requestConfig)
        .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().build())
        .build();
  }

  public JsonNode login(String username, String password) throws IOException {
    var payload = om.createObjectNode();
    payload.put("userAccount", username);
    payload.put("userPassword", password);
    JsonNode res = postJson("/system/userInfo/userLogin", payload);
    if (!"SUCCESS".equalsIgnoreCase(res.path("resultStat").asText())) {
      throw new IOException("登录失败: " + res.path("mess").asText());
    }
    // strongdata 登录响应 data[0].token 作为后续接口请求头 X-Token
    String token = res.path("data").path(0).path("token").asText("");
    if (token != null && !token.isBlank()) {
      this.xToken = token;
    }
    return res;
  }

  public List<Project> getProjectList() throws IOException {
    JsonNode res = postJson("/system/projectUserRela/getProjectList", om.createObjectNode());
    if (!"SUCCESS".equalsIgnoreCase(res.path("resultStat").asText())) {
      throw new IOException("获取项目列表失败: " + res.path("mess").asText());
    }
    List<Project> out = new ArrayList<>();
    for (JsonNode n : res.path("data")) {
      out.add(new Project(n.path("projectId").asText(), n.path("projectName").asText()));
    }
    return out;
  }

  /** 列表查询：POST /system/bpApprovalT/baseApprovalList */
  public JsonNode queryDailyStatList(JsonNode qryParams) throws IOException {
    JsonNode res = postJson("/system/bpApprovalT/baseApprovalList", qryParams);
    if (!"SUCCESS".equalsIgnoreCase(res.path("resultStat").asText())) {
      throw new IOException("查询列表失败: " + res.path("mess").asText());
    }
    return res;
  }

  /** 导出：POST /system/bpApprovalT/exportNoDailyReport，返回可下载文件 URL。 */
  public String exportNoDailyReport(JsonNode qryParams) throws IOException {
    JsonNode res = postJson("/system/bpApprovalT/exportNoDailyReport", qryParams);
    if (!"SUCCESS".equalsIgnoreCase(res.path("resultStat").asText())) {
      throw new IOException("导出失败: " + res.path("mess").asText());
    }
    String path = res.path("data").asText();
    // 前端逻辑：t.data.replace("/APP/web/file/","https://pm.strongdata.com.cn/file/")
    if (path.startsWith("/APP/web/file/")) {
      return path.replace("/APP/web/file/", "https://pm.strongdata.com.cn/file/");
    }
    // 兜底：若后端直接返回完整URL或相对路径
    if (path.startsWith("http://") || path.startsWith("https://")) return path;
    return baseUrl + (path.startsWith("/") ? path : "/" + path);
  }

  public byte[] downloadBytes(String url) throws IOException {
    HttpGet req = new HttpGet(url);
    req.setHeader("User-Agent", userAgent);
    if (xToken != null && !xToken.isBlank()) {
      req.setHeader("X-Token", xToken);
    }
    try (CloseableHttpResponse resp = http.execute(req)) {
      int code = resp.getCode();
      if (code / 100 != 2) {
        throw new IOException("下载失败: http=" + code + ", url=" + url);
      }
      HttpEntity entity = resp.getEntity();
      return entity == null ? new byte[0] : EntityUtils.toByteArray(entity);
    }
  }

  public JsonNode postJson(String path, JsonNode body) throws IOException {
    String url = baseUrl + path;
    HttpPost req = new HttpPost(URI.create(url));
    req.setHeader("User-Agent", userAgent);
    req.setHeader("Accept", ContentType.APPLICATION_JSON.getMimeType());
    if (xToken != null && !xToken.isBlank()) {
      req.setHeader("X-Token", xToken);
    }

    String json = om.writeValueAsString(body == null ? om.createObjectNode() : body);
    req.setEntity(new StringEntity(json, ContentType.APPLICATION_JSON));

    try (CloseableHttpResponse resp = http.execute(req)) {
      int code = resp.getCode();
      String text;
      try {
        text = resp.getEntity() == null ? "" : EntityUtils.toString(resp.getEntity(), StandardCharsets.UTF_8);
      } catch (ParseException e) {
        throw new IOException("解析响应失败: " + url, e);
      }
      if (code / 100 != 2) {
        throw new IOException("HTTP异常: code=" + code + ", url=" + url + ", body=" + text);
      }
      if (text.isBlank()) return om.createObjectNode();
      return om.readTree(text);
    }
  }

  @Override
  public void close() throws Exception {
    http.close();
  }

  public record Project(String projectId, String projectName) {}
}
