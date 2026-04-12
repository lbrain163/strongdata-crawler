package com.pcmp.strongdata.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Objects;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.CloseableHttpResponse;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.ParseException;
import org.apache.hc.core5.http.io.entity.EntityUtils;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;

/**
 * Supabase PostgREST（HTTPS）最小客户端实现：用于对既有表做 upsert 写入。
 *
 * <p>鉴权：service_role key（运行时环境变量注入，不落库不落日志）</p>
 * <ul>
 *   <li>Authorization: Bearer {key}</li>
 *   <li>apikey: {key}</li>
 * </ul>
 *
 * <p>schema 选择：通过 Content-Profile header 指定，例如 pcmp_biz/pcmp_raw。</p>
 */
public class SupabasePostgrestClient implements AutoCloseable {
  private final String baseUrl; // e.g. https://xxx.supabase.co
  private final String serviceRoleKey;
  private final CloseableHttpClient http;
  private final ObjectMapper om = new ObjectMapper();

  public SupabasePostgrestClient(String baseUrl, String serviceRoleKey) {
    this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl 不能为空").replaceAll("/+$", "");
    this.serviceRoleKey = Objects.requireNonNull(serviceRoleKey, "serviceRoleKey 不能为空");

    Timeout t = Timeout.ofSeconds(30);
    RequestConfig cfg = RequestConfig.custom()
        .setConnectTimeout(t)
        .setResponseTimeout(t)
        .build();
    this.http = HttpClients.custom()
        .setDefaultRequestConfig(cfg)
        .setConnectionManager(PoolingHttpClientConnectionManagerBuilder.create().build())
        .build();
  }

  /**
   * 对 table 执行 upsert（批量 JSON 数组）。
   *
   * @param schema schema 名称（如 pcmp_biz / pcmp_raw）
   * @param table table 名称（不含 schema）
   * @param onConflict 唯一键列（逗号分隔），如 source_system,unique_key
   * @param jsonArrayBody JSON 数组字符串（例如: [{"a":1},{"a":2}]）
   */
  public void upsert(String schema, String table, String onConflict, String jsonArrayBody) throws IOException {
    String url = baseUrl + "/rest/v1/" + table + "?on_conflict=" + enc(onConflict);

    HttpPost req = new HttpPost(URI.create(url));
    req.setHeader("Authorization", "Bearer " + serviceRoleKey);
    req.setHeader("apikey", serviceRoleKey);
    req.setHeader("Content-Type", ContentType.APPLICATION_JSON.getMimeType());
    // PostgREST upsert：Prefer: resolution=merge-duplicates
    req.setHeader("Prefer", "resolution=merge-duplicates,return=minimal");
    // 指定写入 schema（Supabase/PostgREST 常用）
    req.setHeader("Content-Profile", schema);

    req.setEntity(new StringEntity(jsonArrayBody, ContentType.APPLICATION_JSON));

    try (CloseableHttpResponse resp = http.execute(req)) {
      int code = resp.getCode();
      if (code / 100 != 2) {
        throw new IOException("PostgREST upsert 失败: http=" + code + ", body=" + readText(resp));
      }
    }
  }

  /** upsert 并返回第一条记录的 id（用于获取 raw_id 供 biz 关联）。 */
  public long upsertReturningFirstId(String schema, String table, String onConflict, String jsonArrayBody)
      throws IOException {
    String url = baseUrl + "/rest/v1/" + table + "?on_conflict=" + enc(onConflict);

    HttpPost req = new HttpPost(URI.create(url));
    req.setHeader("Authorization", "Bearer " + serviceRoleKey);
    req.setHeader("apikey", serviceRoleKey);
    req.setHeader("Content-Type", ContentType.APPLICATION_JSON.getMimeType());
    req.setHeader("Prefer", "resolution=merge-duplicates,return=representation");
    req.setHeader("Content-Profile", schema);
    req.setEntity(new StringEntity(jsonArrayBody, ContentType.APPLICATION_JSON));

    try (CloseableHttpResponse resp = http.execute(req)) {
      int code = resp.getCode();
      String text = readText(resp);
      if (code / 100 != 2) {
        throw new IOException("PostgREST upsert(returning) 失败: http=" + code + ", body=" + text);
      }
      JsonNode node = om.readTree(text == null ? "[]" : text);
      if (node.isArray() && node.size() > 0) {
        return node.get(0).path("id").asLong();
      }
      throw new IOException("PostgREST 未返回 id（请确认表有 id 列且 return=representation 生效）");
    }
  }

  private static String enc(String s) {
    return URLEncoder.encode(s, StandardCharsets.UTF_8);
  }

  private static String readText(CloseableHttpResponse resp) throws IOException {
    try {
      return resp.getEntity() == null ? "" : EntityUtils.toString(resp.getEntity(), StandardCharsets.UTF_8);
    } catch (ParseException e) {
      return "<parse-error>";
    }
  }

  @Override
  public void close() throws Exception {
    http.close();
  }
}
