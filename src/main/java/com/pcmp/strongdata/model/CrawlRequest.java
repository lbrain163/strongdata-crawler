package com.pcmp.strongdata.model;

import java.time.LocalDate;
import java.util.List;

public class CrawlRequest {
  private List<String> projects;
  private LocalDate from;
  private LocalDate to;
  /** 查询类型：已提交日报=3，未提交日报=1，工作量不饱和=2 */
  private String flag;
  /** true 时忽略已存在的输出文件，强制重跑 */
  private boolean force;

  public List<String> getProjects() { return projects; }
  public void setProjects(List<String> projects) { this.projects = projects; }
  public LocalDate getFrom() { return from; }
  public void setFrom(LocalDate from) { this.from = from; }
  public LocalDate getTo() { return to; }
  public void setTo(LocalDate to) { this.to = to; }
  public String getFlag() { return flag; }
  public void setFlag(String flag) { this.flag = flag; }
  public boolean isForce() { return force; }
  public void setForce(boolean force) { this.force = force; }
}

