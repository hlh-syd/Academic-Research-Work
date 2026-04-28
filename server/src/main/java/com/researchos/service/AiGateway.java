package com.researchos.service;

import com.researchos.config.ResearchOsProperties;
import com.researchos.support.ApiException;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Service
public class AiGateway {
  private final ResearchOsProperties properties;
  private final RestTemplate restTemplate = new RestTemplate();

  public AiGateway(ResearchOsProperties properties) {
    this.properties = properties;
  }

  @SuppressWarnings("unchecked")
  public String complete(String system, String user) {
    if (blank(properties.ai().baseUrl()) || blank(properties.ai().apiKey())) {
      throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "AI 服务未配置：请设置 AI_BASE_URL 与 AI_API_KEY 环境变量");
    }
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(properties.ai().apiKey());
    headers.setContentType(MediaType.APPLICATION_JSON);
    Map<String, Object> body = Map.of(
        "model", properties.ai().model(),
        "messages", List.of(
            Map.of("role", "system", "content", system),
            Map.of("role", "user", "content", user)
        ),
        "temperature", 0.2
    );
    try {
      Map<String, Object> response = restTemplate.postForObject(chatCompletionsUrl(), new HttpEntity<>(body, headers), Map.class);
      if (response == null || !(response.get("choices") instanceof List<?> choices) || choices.isEmpty()) {
        throw new ApiException(HttpStatus.BAD_GATEWAY, "AI 服务返回为空");
      }
      Map<String, Object> first = (Map<String, Object>) choices.get(0);
      Map<String, Object> message = (Map<String, Object>) first.get("message");
      return String.valueOf(message.getOrDefault("content", ""));
    } catch (RestClientException ex) {
      throw new ApiException(HttpStatus.BAD_GATEWAY, "AI 服务调用失败：" + ex.getMessage());
    }
  }

  public String modelName() {
    return properties.ai().model();
  }

  private String chatCompletionsUrl() {
    String baseUrl = properties.ai().baseUrl();
    if (baseUrl.endsWith("/chat/completions")) return baseUrl;
    return baseUrl.replaceAll("/+$", "") + "/chat/completions";
  }

  private boolean blank(String value) {
    return value == null || value.isBlank();
  }
}
