package com.researchos.service;

import com.researchos.dto.ApiDtos.*;
import com.researchos.support.Db;
import com.researchos.support.DtoMapper;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiService {
  private final JdbcTemplate jdbc;
  private final AiGateway aiGateway;

  public AiService(JdbcTemplate jdbc, AiGateway aiGateway) {
    this.jdbc = jdbc;
    this.aiGateway = aiGateway;
  }

  public List<AiToolDTO> tools() {
    return jdbc.query("SELECT * FROM ai_tools WHERE enabled = 1 ORDER BY sort_no, id", (rs, rowNum) -> DtoMapper.tool(Db.row(rs)));
  }

  @Transactional
  public PromptOptimizeResponse optimizePrompt(Long userId, PromptOptimizeRequest request) {
    String optimized = aiGateway.complete("你是学术研究提示词优化助手。输出可直接复制使用的中文提示词，并包含角色、任务、输入、输出格式、约束和质量标准。", request.originalPrompt());
    jdbc.update("INSERT INTO prompt_optimizations (user_id, original_prompt, optimized_prompt, model_name) VALUES (?, ?, ?, ?)",
        userId, request.originalPrompt(), optimized, aiGateway.modelName());
    return new PromptOptimizeResponse(optimized);
  }

  @Transactional
  public BioAskResponse askBio(Long userId, BioAskRequest request) {
    String answer = aiGateway.complete("你是严谨的 Bio 生物医学研究助手。输出 Markdown，标注证据层级、可能机制、实验建议和待验证假设。", request.question());
    jdbc.update("INSERT INTO bio_qa_records (user_id, question, answer_md, model_name) VALUES (?, ?, ?, ?)",
        userId, request.question(), answer, aiGateway.modelName());
    return new BioAskResponse(answer);
  }
}
