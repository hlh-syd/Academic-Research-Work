package com.researchos.service;

import com.researchos.config.ResearchOsProperties;
import com.researchos.dto.ApiDtos.*;
import com.researchos.support.ApiException;
import com.researchos.support.Db;
import com.researchos.support.DtoMapper;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

@Service
public class WebSearchService {
  private final JdbcTemplate jdbc;
  private final ResearchOsProperties properties;
  private final AiGateway aiGateway;
  private final RestTemplate restTemplate = new RestTemplate();

  public WebSearchService(JdbcTemplate jdbc, ResearchOsProperties properties, AiGateway aiGateway) {
    this.jdbc = jdbc;
    this.properties = properties;
    this.aiGateway = aiGateway;
  }

  @Transactional
  @SuppressWarnings("unchecked")
  public WebSearchResponse search(Long userId, WebSearchRequest request) {
    String result;
    if (properties.search().webProviderUrl() != null && !properties.search().webProviderUrl().isBlank()) {
      Map<String, Object> provider = restTemplate.postForObject(properties.search().webProviderUrl(), Map.of("query", request.queryText(), "source", request.source()), Map.class);
      result = provider == null ? "" : String.valueOf(provider.getOrDefault("resultMd", ""));
    } else {
      result = aiGateway.complete("你是多源网页搜索整理助手。根据用户主题输出 Markdown，包含摘要、关键观点、可验证来源建议、下一步研究动作。不要编造具体 URL。",
          "来源类型：" + request.source() + "\n搜索主题：" + request.queryText());
    }
    jdbc.update("INSERT INTO web_searches (user_id, source, query_text, result_md) VALUES (?, ?, ?, ?)", userId, request.source(), request.queryText(), result);
    Long id = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    return new WebSearchResponse(id, request.source(), request.queryText(), result);
  }

  public List<WebSearchHistoryDTO> history(Long userId) {
    return jdbc.query("SELECT * FROM web_searches WHERE user_id = ? ORDER BY created_at DESC LIMIT 30", (rs, rowNum) -> DtoMapper.webSearch(Db.row(rs)), userId);
  }

  @Transactional
  public SaveMarkdownResponse save(Long userId, Long searchId) {
    int updated = jdbc.update("UPDATE web_searches SET saved = 1 WHERE id = ? AND user_id = ?", searchId, userId);
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "搜索记录不存在");
    return new SaveMarkdownResponse(true);
  }
}
