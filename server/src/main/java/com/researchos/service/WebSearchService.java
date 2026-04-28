package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.researchos.config.ResearchOsProperties;
import com.researchos.dto.ApiDtos.*;
import com.researchos.entity.WebSearchEntity;
import com.researchos.mapper.WebSearchMapper;
import com.researchos.support.ApiException;
import com.researchos.support.DtoMapper;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

@Service
public class WebSearchService {
  private final WebSearchMapper webSearchMapper;
  private final ResearchOsProperties properties;
  private final AiGateway aiGateway;
  private final RestTemplate restTemplate = new RestTemplate();

  public WebSearchService(WebSearchMapper webSearchMapper, ResearchOsProperties properties, AiGateway aiGateway) {
    this.webSearchMapper = webSearchMapper;
    this.properties = properties;
    this.aiGateway = aiGateway;
  }

  @Transactional
  @SuppressWarnings("unchecked")
  public WebSearchResponse search(Long userId, WebSearchRequest request) {
    String result;
    if (properties.search().webProviderUrl() != null && !properties.search().webProviderUrl().isBlank()) {
      Map<String, Object> provider = restTemplate.postForObject(
          properties.search().webProviderUrl(),
          Map.of("query", request.queryText(), "source", request.source()),
          Map.class);
      result = provider == null ? "" : String.valueOf(provider.getOrDefault("resultMd", ""));
    } else {
      result = aiGateway.complete(
          "You are a web research assistant. Return Markdown summary and next steps. Never fabricate URLs.",
          "Source: " + request.source() + "\nTopic: " + request.queryText());
    }

    WebSearchEntity entity = new WebSearchEntity();
    entity.setUserId(userId);
    entity.setSource(request.source());
    entity.setQueryText(request.queryText());
    entity.setResultMd(result);
    entity.setSaved(0);
    webSearchMapper.insert(entity);
    return new WebSearchResponse(entity.getId(), request.source(), request.queryText(), result);
  }

  public List<WebSearchHistoryDTO> history(Long userId) {
    return webSearchMapper.selectList(new LambdaQueryWrapper<WebSearchEntity>()
            .eq(WebSearchEntity::getUserId, userId)
            .orderByDesc(WebSearchEntity::getCreatedAt)
            .last("LIMIT 30"))
        .stream()
        .map(DtoMapper::webSearch)
        .toList();
  }

  @Transactional
  public SaveMarkdownResponse save(Long userId, Long searchId) {
    int updated = webSearchMapper.update(
        null,
        new LambdaUpdateWrapper<WebSearchEntity>()
            .set(WebSearchEntity::getSaved, 1)
            .eq(WebSearchEntity::getId, searchId)
            .eq(WebSearchEntity::getUserId, userId));
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "Search history not found");
    return new SaveMarkdownResponse(true);
  }
}
