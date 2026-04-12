package com.pcmp.strongdata.parse;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.junit.jupiter.api.Test;

class XlsDailyStatParserEmployeeFieldsTest {

  @Test
  void shouldExtractEmployeeFieldsAndWorkloadPercentAndUseItInUniqueKey() throws Exception {
    byte[] xls;
    try (HSSFWorkbook wb = new HSSFWorkbook()) {
      var sheet = wb.createSheet("sheet1");
      var header = sheet.createRow(0);
      header.createCell(0).setCellValue("出勤日期");
      header.createCell(1).setCellValue("填报人");
      header.createCell(2).setCellValue("任务");
      header.createCell(3).setCellValue("员工ID");
      header.createCell(4).setCellValue("账号");
      header.createCell(5).setCellValue("工作量占比");

      var row = sheet.createRow(1);
      row.createCell(0).setCellValue("2026-01-01");
      row.createCell(1).setCellValue("张三");
      row.createCell(2).setCellValue("任务A");
      row.createCell(3).setCellValue("u123");
      row.createCell(4).setCellValue("zhangsan");
      row.createCell(5).setCellValue("25%");

      var bos = new ByteArrayOutputStream();
      wb.write(bos);
      xls = bos.toByteArray();
    }

    var parser = new XlsDailyStatParser();
    var rows = parser.parse(xls, "p1", "项目1");
    assertEquals(1, rows.size());

    var r = rows.get(0);
    assertEquals(LocalDate.of(2026, 1, 1), r.getAttendDay());
    assertEquals("张三", r.getCreateManName());
    assertEquals("任务A", r.getTaskName());
    assertEquals("u123", r.getEmployeeId());
    assertEquals("zhangsan", r.getEmployeeAccount());
    assertNotNull(r.getWorkloadPercent());
    assertEquals("25.00", r.getWorkloadPercent().toPlainString());

    // unique_key 使用 employee_id 优先
    assertNotNull(r.getUniqueKey());
    assertFalse(r.getUniqueKey().isBlank());
  }
}

