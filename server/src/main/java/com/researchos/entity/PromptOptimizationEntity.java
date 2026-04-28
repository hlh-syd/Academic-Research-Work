package com.researchos.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("prompt_optimizations")
public class PromptOptimizationEntity {
  @TableId(value = "id", type = IdType.AUTO)
  private Long id;

  @TableField("user_id")
  private Long userId;

  @TableField("original_prompt")
  private String originalPrompt;

  @TableField("optimized_prompt")
  private String optimizedPrompt;

  @TableField("model_name")
  private String modelName;

  @TableField("created_at")
  private LocalDateTime createdAt;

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

  public String getOriginalPrompt() {
    return originalPrompt;
  }

  public void setOriginalPrompt(String originalPrompt) {
    this.originalPrompt = originalPrompt;
  }

  public String getOptimizedPrompt() {
    return optimizedPrompt;
  }

  public void setOptimizedPrompt(String optimizedPrompt) {
    this.optimizedPrompt = optimizedPrompt;
  }

  public String getModelName() {
    return modelName;
  }

  public void setModelName(String modelName) {
    this.modelName = modelName;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(LocalDateTime createdAt) {
    this.createdAt = createdAt;
  }

}
