package com.pcmp.strongdata.model;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.time.LocalDate;

public class BizDailyStatRow {
  private String projectId;
  private String projectName;
  private LocalDate attendDay;
  private String createManName;
  private String employeeId;
  private String employeeAccount;
  private String taskName;
  /** 工作量百分比：0-100（例如 25.00 表示 25%） */
  private BigDecimal workloadPercent;
  private String uniqueKey;
  private ObjectNode extraJson;

  public String getProjectId() { return projectId; }
  public void setProjectId(String projectId) { this.projectId = projectId; }
  public String getProjectName() { return projectName; }
  public void setProjectName(String projectName) { this.projectName = projectName; }
  public LocalDate getAttendDay() { return attendDay; }
  public void setAttendDay(LocalDate attendDay) { this.attendDay = attendDay; }
  public String getCreateManName() { return createManName; }
  public void setCreateManName(String createManName) { this.createManName = createManName; }
  public String getEmployeeId() { return employeeId; }
  public void setEmployeeId(String employeeId) { this.employeeId = employeeId; }
  public String getEmployeeAccount() { return employeeAccount; }
  public void setEmployeeAccount(String employeeAccount) { this.employeeAccount = employeeAccount; }
  public String getTaskName() { return taskName; }
  public void setTaskName(String taskName) { this.taskName = taskName; }
  public BigDecimal getWorkloadPercent() { return workloadPercent; }
  public void setWorkloadPercent(BigDecimal workloadPercent) { this.workloadPercent = workloadPercent; }
  public String getUniqueKey() { return uniqueKey; }
  public void setUniqueKey(String uniqueKey) { this.uniqueKey = uniqueKey; }
  public ObjectNode getExtraJson() { return extraJson; }
  public void setExtraJson(ObjectNode extraJson) { this.extraJson = extraJson; }
}
