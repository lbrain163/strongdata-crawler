package com.pcmp.strongdata.config;

import java.util.ArrayList;
import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "pm")
public class PmProperties {
  private String baseUrl;
  private String username;
  private String password;
  /** 查询类型：已提交日报=3，未提交日报=1，工作量不饱和=2 */
  private String flag = "3";
  /** 项目名称列表（首版用名称匹配 projectId） */
  private List<String> projects = new ArrayList<>();

  public String getBaseUrl() { return baseUrl; }
  public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
  public String getUsername() { return username; }
  public void setUsername(String username) { this.username = username; }
  public String getPassword() { return password; }
  public void setPassword(String password) { this.password = password; }
  public String getFlag() { return flag; }
  public void setFlag(String flag) { this.flag = flag; }
  public List<String> getProjects() { return projects; }
  public void setProjects(List<String> projects) { this.projects = projects; }
}

