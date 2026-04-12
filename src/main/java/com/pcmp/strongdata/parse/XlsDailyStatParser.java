package com.pcmp.strongdata.parse;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pcmp.strongdata.model.BizDailyStatRow;
import com.pcmp.strongdata.util.Sha256Util;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

/**
 * 解析 strongdata 导出的 .xls（HSSF）。
 *
 * <p>策略：第 1 行为表头，从第 2 行开始逐行读取。每行输出：</p>
 * <ul>
 *   <li>关键字段：出勤日期、填报人、任务</li>
 *   <li>extra_json：全量列名->值</li>
 *   <li>unique_key：sha256(projectId|attendDay|createManName|taskName)</li>
 * </ul>
 *
 * <p>注意：Excel 列名可能会变更，这里用“候选列名集合”做提取，提取不到则给默认值并由上层记录 warning。</p>
 */
public class XlsDailyStatParser {
  private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private final ObjectMapper om = new ObjectMapper();

  private final List<String> attendDayCandidates = List.of("出勤日期", "日期");
  private final List<String> createManCandidates = List.of("填报人", "员工姓名", "姓名", "创建人");
  private final List<String> taskCandidates = List.of("任务", "工作任务", "工作内容", "任务名称");
  private final List<String> employeeIdCandidates = List.of("员工ID", "用户ID", "userId", "userid");
  private final List<String> employeeAccountCandidates = List.of("账号", "工号", "userAccount", "useraccount");
  private final List<String> workloadPercentCandidates = List.of("工作量占比", "工作量百分比", "占比", "百分比", "工作量%");

  public List<BizDailyStatRow> parse(byte[] xlsBytes, String projectId, String projectName) throws Exception {
    Objects.requireNonNull(xlsBytes, "xlsBytes 不能为空");
    List<BizDailyStatRow> out = new ArrayList<>();

    try (HSSFWorkbook wb = new HSSFWorkbook(new ByteArrayInputStream(xlsBytes))) {
      Sheet sheet = wb.getNumberOfSheets() > 0 ? wb.getSheetAt(0) : null;
      if (sheet == null) return out;

      Row header = sheet.getRow(sheet.getFirstRowNum());
      if (header == null) return out;
      Map<Integer, String> colIdxToName = readHeader(header);
      int lastRow = sheet.getLastRowNum();
      for (int r = header.getRowNum() + 1; r <= lastRow; r++) {
        Row row = sheet.getRow(r);
        if (row == null) continue;

        ObjectNode extra = om.createObjectNode();
        boolean allBlank = true;
        for (Map.Entry<Integer, String> e : colIdxToName.entrySet()) {
          String colName = e.getValue();
          Object val = readCellValue(row.getCell(e.getKey()));
          if (val != null && !(val instanceof String s && s.isBlank())) allBlank = false;
          if (val == null) extra.putNull(colName);
          else if (val instanceof Number n) extra.put(colName, n.doubleValue());
          else extra.put(colName, String.valueOf(val));
        }
        if (allBlank) continue;

        LocalDate attendDay = pickDate(extra, attendDayCandidates);
        String createMan = pickString(extra, createManCandidates);
        String employeeId = pickString(extra, employeeIdCandidates);
        String employeeAccount = pickString(extra, employeeAccountCandidates);
        String task = pickString(extra, taskCandidates);
        BigDecimal workloadPercent = pickPercent(extra, workloadPercentCandidates);
        if (task == null || task.isBlank()) task = "(空任务)";
        if (createMan == null || createMan.isBlank()) createMan = "(空姓名)";
        if (attendDay == null) {
          // 兜底：若无法解析日期，仍产出行，日期设为 1970-01-01，便于在数据质量检查中发现
          attendDay = LocalDate.of(1970, 1, 1);
        }

        BizDailyStatRow one = new BizDailyStatRow();
        one.setProjectId(projectId);
        one.setProjectName(projectName);
        one.setAttendDay(attendDay);
        one.setCreateManName(createMan);
        one.setEmployeeId(blankToNull(employeeId));
        one.setEmployeeAccount(blankToNull(employeeAccount));
        one.setTaskName(task);
        one.setWorkloadPercent(workloadPercent);
        one.setExtraJson(extra);
        String empKey = firstNonBlank(one.getEmployeeId(), one.getEmployeeAccount(), createMan);
        one.setUniqueKey(Sha256Util.sha256Hex(projectId + "|" + attendDay + "|" + empKey + "|" + task));
        out.add(one);
      }
    }

    return out;
  }

  private Map<Integer, String> readHeader(Row header) {
    Map<Integer, String> map = new HashMap<>();
    short last = header.getLastCellNum();
    for (int c = 0; c < last; c++) {
      Cell cell = header.getCell(c);
      if (cell == null) continue;
      Object v = readCellValue(cell);
      if (v == null) continue;
      String name = String.valueOf(v).trim();
      if (name.isBlank()) continue;
      map.put(c, name);
    }
    return map;
  }

  private static Object readCellValue(Cell cell) {
    if (cell == null) return null;
    CellType type = cell.getCellType();
    if (type == CellType.FORMULA) type = cell.getCachedFormulaResultType();

    return switch (type) {
      case BLANK -> null;
      case BOOLEAN -> cell.getBooleanCellValue();
      case NUMERIC -> {
        if (DateUtil.isCellDateFormatted(cell)) {
          var d = cell.getDateCellValue().toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
          yield d;
        }
        yield cell.getNumericCellValue();
      }
      case STRING -> cell.getStringCellValue();
      default -> cell.toString();
    };
  }

  private LocalDate pickDate(ObjectNode extra, List<String> candidates) {
    for (String k : candidates) {
      if (!extra.has(k) || extra.get(k).isNull()) continue;
      String v = extra.get(k).asText();
      if (v == null || v.isBlank()) continue;
      // 常见格式：yyyy-MM-dd 或 yyyy/MM/dd
      v = v.trim().replace('/', '-');
      try {
        return LocalDate.parse(v, D);
      } catch (Exception ignore) {}
    }
    return null;
  }

  private String pickString(ObjectNode extra, List<String> candidates) {
    for (String k : candidates) {
      if (!extra.has(k) || extra.get(k).isNull()) continue;
      String v = extra.get(k).asText();
      if (v != null && !v.isBlank()) return v.trim();
    }
    return "";
  }

  private BigDecimal pickPercent(ObjectNode extra, List<String> candidates) {
    for (String k : candidates) {
      if (!extra.has(k) || extra.get(k).isNull()) continue;
      String v = extra.get(k).asText();
      if (v == null || v.isBlank()) continue;
      BigDecimal bd = parsePercent(v.trim());
      if (bd != null) return bd;
    }
    return null;
  }

  /**
   * 解析百分比并统一为 0-100 数值（保留两位小数）。
   * 支持：
   * - "25%" -> 25.00
   * - "25"  -> 25.00
   * - "0.25" -> 25.00（<=1 视为比例）
   */
  private static BigDecimal parsePercent(String s) {
    try {
      String t = s.replace("％", "%").trim();
      boolean hasPct = t.endsWith("%");
      if (hasPct) t = t.substring(0, t.length() - 1).trim();
      if (t.isBlank()) return null;

      BigDecimal v = new BigDecimal(t);
      if (!hasPct && v.compareTo(BigDecimal.ONE) <= 0 && v.compareTo(BigDecimal.ZERO) >= 0) {
        v = v.multiply(BigDecimal.valueOf(100));
      }
      return v.setScale(2, java.math.RoundingMode.HALF_UP);
    } catch (Exception ignore) {
      return null;
    }
  }

  private static String firstNonBlank(String... ss) {
    if (ss == null) return "";
    for (String s : ss) {
      if (s != null && !s.isBlank()) return s;
    }
    return "";
  }

  private static String blankToNull(String s) {
    if (s == null) return null;
    String t = s.trim();
    return t.isBlank() ? null : t;
  }
}
