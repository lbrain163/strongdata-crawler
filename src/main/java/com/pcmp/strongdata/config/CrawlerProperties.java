package com.pcmp.strongdata.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "crawler")
public class CrawlerProperties {
  private String outputDir = "./output";
  private String sliceMode = "WEEK";
  private int pageSize = 50;
  private String userAgent = "pcmp-strongdata-crawler/0.0.1";
  private Duration timeout = Duration.ofSeconds(30);

  public String getOutputDir() { return outputDir; }
  public void setOutputDir(String outputDir) { this.outputDir = outputDir; }
  public String getSliceMode() { return sliceMode; }
  public void setSliceMode(String sliceMode) { this.sliceMode = sliceMode; }
  public int getPageSize() { return pageSize; }
  public void setPageSize(int pageSize) { this.pageSize = pageSize; }
  public String getUserAgent() { return userAgent; }
  public void setUserAgent(String userAgent) { this.userAgent = userAgent; }
  public Duration getTimeout() { return timeout; }
  public void setTimeout(Duration timeout) { this.timeout = timeout; }
}

