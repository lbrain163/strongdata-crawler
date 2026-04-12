package com.pcmp.strongdata.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.pcmp.strongdata.client.StrongdataApiClient;
import com.pcmp.strongdata.config.CrawlerProperties;
import com.pcmp.strongdata.config.PmProperties;
import com.pcmp.strongdata.config.SupabaseProperties;
import com.pcmp.strongdata.parse.XlsDailyStatParser;
import com.pcmp.strongdata.rest.SupabasePostgrestClient;
import com.pcmp.strongdata.storage.SupabaseStorageClient;
import com.pcmp.strongdata.model.CrawlRequest;
import com.pcmp.strongdata.util.DateSliceUtil;
import com.pcmp.strongdata.util.DateSliceUtil.Mode;
import com.pcmp.strongdata.util.Sha256Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class DailyStatCrawlService {
  private static final Logger log = LoggerFactory.getLogger(DailyStatCrawlService.class);
  private static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyy-MM-dd");

  private final PmProperties pm;
  private final CrawlerProperties crawler;
  private final SupabaseProperties supabase;
  private final ObjectMapper om = new ObjectMapper();
  private final XlsDailyStatParser xlsParser = new XlsDailyStatParser();

  public DailyStatCrawlService(PmProperties pm, CrawlerProperties crawler, SupabaseProperties supabase) {
    this.pm = pm;
    this.crawler = crawler;
    this.supabase = supabase;
  }

  public Path crawl(CrawlRequest req) throws Exception {
    Objects.requireNonNull(req, "req 不能为空");
    LocalDate from = Objects.requireNonNull(req.getFrom(), "from 不能为空");
    LocalDate to = Objects.requireNonNull(req.getTo(), "to 不能为空");
    String flag = req.getFlag() != null ? req.getFlag() : pm.getFlag();
    List<String> projects = (req.getProjects() == null || req.getProjects().isEmpty())
        ? pm.getProjects()
        : req.getProjects();

    if (pm.getUsername() == null || pm.getUsername().isBlank()
        || pm.getPassword() == null || pm.getPassword().isBlank()) {
      throw new IllegalStateException("未配置账号密码：请设置环境变量 PM_USERNAME / PM_PASSWORD");
    }

    Mode mode = Mode.valueOf(crawler.getSliceMode().toUpperCase());
    List<DateSliceUtil.Slice> slices = DateSliceUtil.split(from, to, mode);

    Path outDir = Path.of(crawler.getOutputDir())
        .resolve("daily-stat-" + System.currentTimeMillis());
    Files.createDirectories(outDir);

    String supabaseUrl = System.getenv("SUPABASE_URL");
    String supabaseKey = System.getenv("SUPABASE_SERVICE_ROLE_KEY");
    if (supabaseUrl == null || supabaseUrl.isBlank() || supabaseKey == null || supabaseKey.isBlank()) {
      throw new IllegalStateException("未配置 SUPABASE_URL / SUPABASE_SERVICE_ROLE_KEY（用于上传 Storage 与写入数据库）");
    }

    try (StrongdataApiClient client = new StrongdataApiClient(
        pm.getBaseUrl(), crawler.getUserAgent(), crawler.getTimeout());
         SupabaseStorageClient storage = new SupabaseStorageClient(supabaseUrl, supabaseKey, crawler.getTimeout());
         SupabasePostgrestClient postgrest = new SupabasePostgrestClient(supabaseUrl, supabaseKey)) {

      log.info("登录中：{}", pm.getUsername());
      client.login(pm.getUsername(), pm.getPassword());

      Map<String, String> projectNameToId = loadProjectIdMap(client);
      storage.ensureBucketExists(supabase.getStorageBucket(), false);
      for (String projectName : projects) {
        String projectId = projectNameToId.get(projectName);
        if (projectId == null || projectId.isBlank()) {
          throw new IllegalStateException("未找到项目ID（请检查项目名称是否一致）: " + projectName);
        }

        for (DateSliceUtil.Slice slice : slices) {
          Path marker = outDir.resolve(safeFilename(projectName) + "-" + D.format(slice.from())
              + "_" + D.format(slice.to()) + ".done");
          if (Files.exists(marker) && !req.isForce()) {
            log.info("跳过已完成分片：{} {}~{}", projectName, slice.from(), slice.to());
            continue;
          }

          ObjectNode qry = buildQryParams(projectId, slice.from(), slice.to(), flag);
          String exportUrl = client.exportNoDailyReport(qry);
          byte[] xlsx = client.downloadBytes(exportUrl);
          String sha256 = Sha256Util.sha256Hex(xlsx);

          String baseName = safeFilename(projectName) + "-" + D.format(slice.from())
              + "_" + D.format(slice.to());
          String ext = guessExcelExt(exportUrl);
          Files.write(outDir.resolve(baseName + ext), xlsx);

          ObjectNode raw = om.createObjectNode();
          raw.put("projectName", projectName);
          raw.put("projectId", projectId);
          raw.put("from", D.format(slice.from()));
          raw.put("to", D.format(slice.to()));
          raw.put("flag", flag);
          raw.set("qryParams", qry);
          raw.put("exportUrl", exportUrl);
          raw.put("fileExt", ext);
          raw.put("xlsxBytes", xlsx.length);
          raw.put("sha256", sha256);
          Files.writeString(outDir.resolve(baseName + ".raw.json"),
              om.writerWithDefaultPrettyPrinter().writeValueAsString(raw));

          // 1) 上传到 Supabase Storage
          String objectKey = buildObjectKey(projectId, slice.from(), slice.to(), sha256, ext);
          storage.uploadObject(
              supabase.getStorageBucket(),
              objectKey,
              xlsx,
              guessContentType(ext)
          );

          // 2) raw upsert（PostgREST，返回 rawId）
          Map<String, Object> rawRow = new HashMap<>();
          rawRow.put("source_system", "strongdata");
          rawRow.put("project_id", projectId);
          rawRow.put("project_name", projectName);
          rawRow.put("flag", flag);
          rawRow.put("date_from", D.format(slice.from()));
          rawRow.put("date_to", D.format(slice.to()));
          rawRow.put("export_url", exportUrl);
          rawRow.put("file_ext", ext);
          rawRow.put("file_sha256", sha256);
          rawRow.put("file_size_bytes", xlsx.length);
          rawRow.put("storage_bucket", supabase.getStorageBucket());
          rawRow.put("storage_object_key", objectKey);
          long rawId = postgrest.upsertReturningFirstId(
              "pcmp_raw",
              "strongdata_export_raw",
              "source_system,project_id,flag,date_from,date_to,file_sha256",
              om.writeValueAsString(List.of(rawRow))
          );

          // 3) 解析并写入 biz
          var rows = xlsParser.parse(xlsx, projectId, projectName);
          final int batchSize = 200;
          List<Map<String, Object>> batch = new ArrayList<>(batchSize);
          for (var row : rows) {
            Map<String, Object> one = new HashMap<>();
            one.put("source_system", "strongdata");
            one.put("unique_key", row.getUniqueKey());
            one.put("project_id", row.getProjectId());
            one.put("project_name", row.getProjectName());
            one.put("attend_day", D.format(row.getAttendDay()));
            one.put("employee_id", row.getEmployeeId());
            one.put("employee_account", row.getEmployeeAccount());
            one.put("create_man_name", row.getCreateManName());
            one.put("task_name", row.getTaskName());
            one.put("workload_percent", row.getWorkloadPercent() == null ? null : row.getWorkloadPercent());
            one.put("raw_id", rawId);
            one.put("extra_json", row.getExtraJson());
            batch.add(one);

            if (batch.size() >= batchSize) {
              postgrest.upsert(
                  "pcmp_biz",
                  "strongdata_daily_stat_detail",
                  "source_system,unique_key",
                  om.writeValueAsString(batch)
              );
              batch.clear();
            }
          }
          if (!batch.isEmpty()) {
            postgrest.upsert(
                "pcmp_biz",
                "strongdata_daily_stat_detail",
                "source_system,unique_key",
                om.writeValueAsString(batch)
            );
          }

          Files.writeString(marker, "ok");
          log.info("完成分片：{} {}~{} bytes={} rows={} sha256={}",
              projectName, slice.from(), slice.to(), xlsx.length, rows.size(), sha256);
        }
      }
    }

    return outDir;
  }

  private Map<String, String> loadProjectIdMap(StrongdataApiClient client) throws IOException {
    List<StrongdataApiClient.Project> list = client.getProjectList();
    Map<String, String> map = new HashMap<>();
    for (var p : list) {
      if (p.projectName() == null) continue;
      map.put(p.projectName().trim(), p.projectId());
    }
    return map;
  }

  private ObjectNode buildQryParams(String projectId, LocalDate from, LocalDate to, String flag) {
    ObjectNode qry = om.createObjectNode();
    qry.put("projectId", projectId);
    qry.put("createManName", "");
    // 前端传的是 attendDay: [from, to]
    qry.putArray("attendDay").add(D.format(from)).add(D.format(to));
    qry.put("chargePersonName", "");
    qry.put("flag", flag);
    qry.put("pageNum", 1);
    qry.put("pageSize", crawler.getPageSize());
    return qry;
  }

  private static String safeFilename(String name) {
    return name.replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
  }

  private static String guessExcelExt(String exportUrl) {
    if (exportUrl == null) return ".xls";
    String lower = exportUrl.toLowerCase();
    if (lower.contains(".xlsx")) return ".xlsx";
    if (lower.contains(".xls")) return ".xls";
    // 兜底：该系统导出默认是 .xls
    return ".xls";
  }

  private static String buildObjectKey(String projectId, LocalDate from, LocalDate to, String sha256, String ext) {
    return "strongdata/daily-stat/" + projectId + "/" + D.format(from) + "_" + D.format(to) + "/" + sha256 + ext;
  }

  private static String guessContentType(String ext) {
    if (ext == null) return "application/vnd.ms-excel";
    String lower = ext.toLowerCase();
    if (lower.endsWith(".xlsx")) {
      return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    }
    return "application/vnd.ms-excel";
  }
}
