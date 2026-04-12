package com.pcmp.strongdata.storage;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/**
 * 说明：当前沙箱环境缺少 Maven，且未引入 MockWebServer/WireMock。
 * 这里先做最轻量的“构造校验”，确保不会出现空配置直接运行。
 */
class SupabaseStorageClientTest {

  @Test
  void shouldFailOnBlankConfig() {
    assertThrows(NullPointerException.class,
        () -> new SupabaseStorageClient(null, "k", Duration.ofSeconds(1)));
    assertThrows(NullPointerException.class,
        () -> new SupabaseStorageClient("https://x.supabase.co", null, Duration.ofSeconds(1)));
  }
}

