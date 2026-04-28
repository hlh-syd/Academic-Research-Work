package com.researchos.controller;

import com.researchos.dto.ApiDtos.*;
import com.researchos.service.WebSearchService;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/web-search")
@Tag(name = "Web Search", description = "Multi-source web search and Markdown saving")
public class WebSearchController {
  private final WebSearchService webSearchService;

  public WebSearchController(WebSearchService webSearchService) {
    this.webSearchService = webSearchService;
  }

  @PostMapping
  @Operation(summary = "Run web search")
  public ApiResponse<WebSearchResponse> search(@RequestAttribute Long userId, @Valid @RequestBody WebSearchRequest body) {
    return ApiResponse.ok(webSearchService.search(userId, body));
  }

  @GetMapping("/history")
  @Operation(summary = "List web search history")
  public ApiResponse<List<WebSearchHistoryDTO>> history(@RequestAttribute Long userId) {
    return ApiResponse.ok(webSearchService.history(userId));
  }

  @PostMapping("/{searchId}/save-markdown")
  @Operation(summary = "Save Markdown result")
  public ApiResponse<SaveMarkdownResponse> save(@RequestAttribute Long userId, @PathVariable Long searchId) {
    return ApiResponse.ok(webSearchService.save(userId, searchId));
  }
}
