package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.researchos.dto.ApiDtos.*;
import com.researchos.entity.AiToolEntity;
import com.researchos.entity.BioQaRecordEntity;
import com.researchos.entity.PromptOptimizationEntity;
import com.researchos.mapper.AiToolMapper;
import com.researchos.mapper.BioQaRecordMapper;
import com.researchos.mapper.PromptOptimizationMapper;
import com.researchos.support.DtoMapper;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiService {
  private final AiToolMapper aiToolMapper;
  private final PromptOptimizationMapper promptOptimizationMapper;
  private final BioQaRecordMapper bioQaRecordMapper;
  private final AiGateway aiGateway;

  public AiService(
      AiToolMapper aiToolMapper,
      PromptOptimizationMapper promptOptimizationMapper,
      BioQaRecordMapper bioQaRecordMapper,
      AiGateway aiGateway) {
    this.aiToolMapper = aiToolMapper;
    this.promptOptimizationMapper = promptOptimizationMapper;
    this.bioQaRecordMapper = bioQaRecordMapper;
    this.aiGateway = aiGateway;
  }

  public List<AiToolDTO> tools() {
    return aiToolMapper.selectList(new LambdaQueryWrapper<AiToolEntity>()
            .eq(AiToolEntity::getEnabled, 1)
            .orderByAsc(AiToolEntity::getSortNo, AiToolEntity::getId))
        .stream()
        .map(DtoMapper::tool)
        .toList();
  }

  @Transactional
  public PromptOptimizeResponse optimizePrompt(Long userId, PromptOptimizeRequest request) {
    String optimized = aiGateway.complete(
        "You are an academic prompt optimizer. Return a production-ready Chinese prompt.",
        request.originalPrompt());
    PromptOptimizationEntity entity = new PromptOptimizationEntity();
    entity.setUserId(userId);
    entity.setOriginalPrompt(request.originalPrompt());
    entity.setOptimizedPrompt(optimized);
    entity.setModelName(aiGateway.modelName());
    promptOptimizationMapper.insert(entity);
    return new PromptOptimizeResponse(optimized);
  }

  @Transactional
  public BioAskResponse askBio(Long userId, BioAskRequest request) {
    String answer = aiGateway.complete(
        "You are a biomedical research assistant. Respond in Markdown with evidence level and experiment suggestions.",
        request.question());
    BioQaRecordEntity entity = new BioQaRecordEntity();
    entity.setUserId(userId);
    entity.setQuestion(request.question());
    entity.setAnswerMd(answer);
    entity.setModelName(aiGateway.modelName());
    bioQaRecordMapper.insert(entity);
    return new BioAskResponse(answer);
  }
}
