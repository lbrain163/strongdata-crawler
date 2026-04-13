package com.pcmp.strongdata.client;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.Test;

class StrongdataApiClientTokenTest {

  @Test
  void shouldCacheTokenAndSendAsXTokenHeader() throws Exception {
    try (MockWebServer server = new MockWebServer()) {
      server.enqueue(new MockResponse().setResponseCode(200).setBody("""
          {"resultStat":"SUCCESS","mess":"登录成功！","data":[{"token":"t-abc"}]}
          """));
      server.enqueue(new MockResponse().setResponseCode(200).setBody("""
          {"resultStat":"SUCCESS","mess":"","data":[{"projectId":"p1","projectName":"项目1"}]}
          """));
      server.start();

      String baseUrl = server.url("/").toString();
      try (StrongdataApiClient client = new StrongdataApiClient(baseUrl.substring(0, baseUrl.length() - 1), "ua", Duration.ofSeconds(3))) {
        client.login("u", "p");
        client.getProjectList();
      }

      var loginReq = server.takeRequest();
      assertEquals("/system/userInfo/userLogin", loginReq.getPath());
      assertNull(loginReq.getHeader("X-Token"));

      var listReq = server.takeRequest();
      assertEquals("/system/projectUserRela/getProjectList", listReq.getPath());
      assertEquals("t-abc", listReq.getHeader("X-Token"));
    }
  }
}

