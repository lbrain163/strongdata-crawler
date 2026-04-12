package com.pcmp.strongdata.rest;

import static org.junit.jupiter.api.Assertions.*;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;

class SupabasePostgrestClientTest {

  @Test
  void upsertShouldSendRequiredHeadersAndQueryParams() throws Exception {
    try (MockWebServer server = new MockWebServer()) {
      server.enqueue(new MockResponse().setResponseCode(201).setBody("[]"));
      server.start();

      String baseUrl = server.url("/").toString();
      try (SupabasePostgrestClient client = new SupabasePostgrestClient(baseUrl, "test-key")) {
        client.upsert(
            "pcmp_biz",
            "strongdata_daily_stat_detail",
            "source_system,unique_key",
            "[{\"source_system\":\"strongdata\",\"unique_key\":\"u1\",\"project_id\":\"p\"}]"
        );
      }

      var req = server.takeRequest();
      assertEquals("POST", req.getMethod());
      assertTrue(req.getPath().startsWith("/rest/v1/strongdata_daily_stat_detail"));
      assertTrue(req.getPath().contains("on_conflict=source_system%2Cunique_key"));
      assertEquals("Bearer test-key", req.getHeader("Authorization"));
      assertEquals("test-key", req.getHeader("apikey"));
      assertNotNull(req.getHeader("Prefer"));
      assertTrue(req.getHeader("Prefer").contains("resolution=merge-duplicates"));
      assertEquals("application/json", req.getHeader("Content-Type"));
      assertEquals("pcmp_biz", req.getHeader("Content-Profile"));
    }
  }

  @Test
  void upsertReturningIdShouldParseResponse() throws Exception {
    try (MockWebServer server = new MockWebServer()) {
      server.enqueue(new MockResponse().setResponseCode(201).setBody("[{\"id\":123}]"));
      server.start();

      String baseUrl = server.url("/").toString();
      try (SupabasePostgrestClient client = new SupabasePostgrestClient(baseUrl, "test-key")) {
        long id = client.upsertReturningFirstId(
            "pcmp_raw",
            "strongdata_export_raw",
            "source_system,project_id,flag,date_from,date_to,file_sha256",
            "[{\"source_system\":\"strongdata\",\"project_id\":\"p1\",\"flag\":\"3\",\"date_from\":\"2026-01-01\",\"date_to\":\"2026-01-02\",\"file_sha256\":\"h\"}]"
        );
        assertEquals(123L, id);
      }

      var req = server.takeRequest();
      assertEquals("POST", req.getMethod());
      assertTrue(req.getHeader("Prefer").contains("return=representation"));
      assertEquals("pcmp_raw", req.getHeader("Content-Profile"));
    }
  }
}
