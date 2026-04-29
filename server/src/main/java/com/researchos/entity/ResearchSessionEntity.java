package com.researchos.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("research_sessions")
public class ResearchSessionEntity {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  @TableField("user_id")
  private Long userId;

  @TableField("title")
  private String title;

  @TableField("date_range_days")
  private Integer dateRangeDays;

  @TableField("keyword_filter")
  private String keywordFilter;

  @TableField("is_active")
  private Integer isActive;

  @TableField("last_search_at")
  private LocalDateTime lastSearchAt;

  @TableField("created_at")
  private LocalDateTime createdAt;

  @TableField("updated_at")
  private LocalDateTime updatedAt;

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

  public String getTitle() {
    return title;
  }

  public void setTitle(String title) {
    this.title = title;
  }

  public Integer getDateRangeDays() {
    return dateRangeDays;
  }

  public void setDateRangeDays(Integer dateRangeDays) {
    this.dateRangeDays = dateRangeDays;
  }

  public String getKeywordFilter() {
    return keywordFilter;
  }

  public void setKeywordFilter(String keywordFilter) {
    this.keywordFilter = keywordFilter;
  }

  public Integer getIsActive() {
    return isActive;
  }

  public void setIsActive(Integer isActive) {
    this.isActive = isActive;
  }

  public LocalDateTime getLastSearchAt() {
    return lastSearchAt;
  }

  public void setLastSearchAt(LocalDateTime lastSearchAt) {
    this.lastSearchAt = lastSearchAt;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(LocalDateTime updatedAt) {
    this.updatedAt = updatedAt;
  }
}
