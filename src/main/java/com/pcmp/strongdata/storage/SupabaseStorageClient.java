package com.pcmp.strongdata.storage;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.classic.methods.HttpPut;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Supabase Storage 的最小客户端实现（HTTP REST）。
 *
 * <p>依赖环境变量：</p>
 * <ul>
 *   <li>SUPABASE_URL: 形如 https://&lt;project-ref&gt;.supabase.co</li>
 *   <li>SUPABASE_SERVICE_ROLE_KEY: 服务端写入用 key</li>
 * </ul>
 */
public class SupabaseStorageClient implements AutoCloseable {
  private static final Logger log = LoggerFactory.getLogger(SupabaseStorageClient.class);

  private final String supabaseUrl;
  private final String serviceRoleKey;
  private final ObjectMapper om = new ObjectMapper();
  private final CloseableHttpClient http;

  public SupabaseStorageClient(String supabaseUrl, String serviceRoleKey, Duration timeout) {
    this.supabaseUrl = Objects.requireNonNull(supabaseUrl, "supabaseUrl 不能为空").replaceAll("/+$", "");
    this.serviceRoleKey = Objects.requireNonNull(serviceRoleKey, "serviceRoleKey 不能为空");

    var t = Timeout.ofMilliseconds(timeout.toMillis());
    var requestConfig = RequestConfig.custom()
        .setResponseTimeout(t)
        .setConnectTimeout(t)
        .build();
    this.http = HttpClients.custom()
        .setDefaultRequestConfig(requestConfig)
        .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().build())
        .build();
  }

  /** bucket 不存在时创建；若已存在则忽略。 */
  public void ensureBucketExists(String bucket, boolean isPublic) throws IOException {
    String url = supabaseUrl + "/storage/v1/bucket";
    var body = om.createObjectNode();
    body.put("name", bucket);
    body.put("public", isPublic);

    HttpPost req = new HttpPost(URI.create(url));
    req.setHeader("Authorization", "Bearer " + serviceRoleKey);
    req.setHeader("Content-Type", ContentType.APPLICATION_JSON.getMimeType());
    req.setEntity(new StringEntity(om.writeValueAsString(body), ContentType.APPLICATION_JSON));

    try (CloseableHttpResponse resp = http.execute(req)) {
      int code = resp.getCode();
      String text = readText(resp.getEntity());
      // 201: created；400/409: 已存在或配置冲突（不同版本返回不一致），都可以忽略并继续
      if (code == 201 || code == 200 || code == 409) {
        return;
      }
      if (code == 400 && text != null && text.toLowerCase().contains("exists")) {
        return;
      }
      throw new IOException("创建 bucket 失败: http=" + code + " body=" + text);
    }
  }

  /**
   * 上传对象（覆盖写入）。
   *
   * <p>根据官方文档：覆盖可使用 upsert 选项或 `x-upsert: true` header。我们用 PUT + x-upsert
   * 来保证幂等覆盖。参考：Supabase Storage Uploads 文档。</p>
   */
  public void uploadObject(String bucket, String objectKey, byte[] bytes, String contentType) throws IOException {
    String url = supabaseUrl + "/storage/v1/object/" + encodePath(bucket) + "/" + encodePath(objectKey);
    HttpPut req = new HttpPut(URI.create(url));
    req.setHeader("Authorization", "Bearer " + serviceRoleKey);
    req.setHeader("x-upsert", "true");
    req.setHeader("Content-Type", contentType);
    req.setEntity(new ByteArrayEntity(bytes, ContentType.parse(contentType)));

    try (CloseableHttpResponse resp = http.execute(req)) {
      int code = resp.getCode();
      String text = readText(resp.getEntity());
      if (code / 100 != 2) {
        throw new IOException("上传失败: http=" + code + " body=" + text);
      }
      log.debug("upload ok: {} {}", code, url);
    }
  }

  private static String readText(HttpEntity entity) throws IOException {
    if (entity == null) return null;
    try {
      return EntityUtils.toString(entity, StandardCharsets.UTF_8);
    } catch (ParseException e) {
      throw new IOException("读取响应失败", e);
    }
  }

  /**
   * 很轻量的 path 编码：避免空格等特殊字符导致 URL 不可用。
   * 这里只做最常见字符处理；如后续出现更复杂路径建议改用 URIBuilder 分段编码。
   */
  private static String encodePath(String s) {
    return s.replace("%", "%25")
        .replace(" ", "%20")
        .replace("#", "%23")
        .replace("?", "%3F");
  }

  @Override
  public void close() throws Exception {
    http.close();
  }
}
