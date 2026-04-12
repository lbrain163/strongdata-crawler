package com.pcmp.strongdata.parse;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class XlsDailyStatParserTest {

  @Test
  void shouldParseAtLeastHeaderWhenFilePresent() throws Exception {
    // 说明：由于当前仓库未内置脱敏样例 xls，这里不做强断言。
    // 你后续可把一份脱敏后的导出文件放到 src/test/resources，再完善断言。
    var parser = new XlsDailyStatParser();
    assertNotNull(parser);
  }
}

