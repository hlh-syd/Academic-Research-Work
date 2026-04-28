package com.researchos.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("focus_sessions")
public class FocusSessionEntity {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  @TableField("user_id")
  private Long userId;

  @TableField("mode")
  private String mode;

  @TableField("planned_seconds")
  private Integer plannedSeconds;

  @TableField("actual_seconds")
  private Integer actualSeconds;

  @TableField("started_at")
  private LocalDateTime startedAt;

  @TableField("ended_at")
  private LocalDateTime endedAt;

  @TableField("status")
  private String status;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getUserId() {
    return userId;
  }

  public void setUserId(Long userId) {
    this.userId = userId;
  }

  public String getMode() {
    return mode;
  }

  public void setMode(String mode) {
    this.mode = mode;
  }

  public Integer getPlannedSeconds() {
    return plannedSeconds;
  }

  public void setPlannedSeconds(Integer plannedSeconds) {
    this.plannedSeconds = plannedSeconds;
  }

  public Integer getActualSeconds() {
    return actualSeconds;
  }

  public void setActualSeconds(Integer actualSeconds) {
    this.actualSeconds = actualSeconds;
  }

  public LocalDateTime getStartedAt() {
    return startedAt;
  }

  public void setStartedAt(LocalDateTime startedAt) {
    this.startedAt = startedAt;
  }

  public LocalDateTime getEndedAt() {
    return endedAt;
  }

  public void setEndedAt(LocalDateTime endedAt) {
    this.endedAt = endedAt;
  }

  public String getStatus() {
    return status;
  }

  public void setStatus(String status) {
    this.status = status;
  }

}
