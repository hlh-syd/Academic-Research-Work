package com.researchos.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("research_search_papers")
public class ResearchSearchPaperEntity {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  @TableField("search_id")
  private Long searchId;

  @TableField("paper_id")
  private Long paperId;

  @TableField("rank_no")
  private Integer rankNo;

  @TableField("created_at")
  private LocalDateTime createdAt;

  public Long getId() {
    return id;
  }

  public void setId(Long id) {
    this.id = id;
  }

  public Long getSearchId() {
    return searchId;
  }

  public void setSearchId(Long searchId) {
    this.searchId = searchId;
  }

  public Long getPaperId() {
    return paperId;
  }

  public void setPaperId(Long paperId) {
    this.paperId = paperId;
  }

  public Integer getRankNo() {
    return rankNo;
  }

  public void setRankNo(Integer rankNo) {
    this.rankNo = rankNo;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

}
