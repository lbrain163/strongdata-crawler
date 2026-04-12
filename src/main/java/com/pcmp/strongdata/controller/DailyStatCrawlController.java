package com.pcmp.strongdata.controller;

import com.pcmp.strongdata.model.CrawlRequest;
import com.pcmp.strongdata.service.DailyStatCrawlService;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/crawl")
public class DailyStatCrawlController {
  private final DailyStatCrawlService service;

  public DailyStatCrawlController(DailyStatCrawlService service) {
    this.service = service;
  }

  /**
   * 手动触发抓取（推荐）。
   *
   * <p>示例：
   * POST /api/crawl/daily-stat
   * {
   *   "from":"2026-01-01",
   *   "to":"2026-03-31",
   *   "flag":"3",
   *   "projects":["铁塔能源-备电237-1"]
   * }
   */
  @PostMapping("/daily-stat")
  public Map<String, Object> crawl(@RequestBody CrawlRequest req) throws Exception {
    Path out = service.crawl(req);
    return Map.of("ok", true, "outputDir", out.toAbsolutePath().toString());
  }

  /**
   * 方便浏览器直接触发（不推荐生产使用）。
   */
  @PostMapping("/daily-stat/quick")
  public Map<String, Object> quick(
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) throws Exception {
    CrawlRequest req = new CrawlRequest();
    req.setFrom(from);
    req.setTo(to);
    Path out = service.crawl(req);
    return Map.of("ok", true, "outputDir", out.toAbsolutePath().toString());
  }
}

