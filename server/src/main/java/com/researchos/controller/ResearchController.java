package com.researchos.controller;

import com.researchos.dto.ApiDtos.*;
import com.researchos.service.ResearchService;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/research")
@Tag(name = "Research", description = "Academic search, papers, summaries, knowledge import, and mind map")
public class ResearchController {
  private final ResearchService researchService;

  public ResearchController(ResearchService researchService) {
    this.researchService = researchService;
  }

  @PostMapping("/search")
  @Operation(summary = "Search academic papers")
  public ApiResponse<ResearchSearchResponse> search(@RequestAttribute Long userId, @Valid @RequestBody ResearchSearchRequest body) {
    return ApiResponse.ok(researchService.search(userId, body));
  }

  @GetMapping("/searches")
  @Operation(summary = "List research searches and recent papers")
  public ApiResponse<ResearchDashboardResponse> searches(@RequestAttribute Long userId) {
    return ApiResponse.ok(researchService.dashboard(userId));
  }

  @GetMapping("/papers")
  @Operation(summary = "List recent papers")
  public ApiResponse<ResearchDashboardResponse> papers(@RequestAttribute Long userId) {
    return ApiResponse.ok(researchService.dashboard(userId));
  }

  @GetMapping("/dashboard")
  @Operation(summary = "Get research dashboard")
  public ApiResponse<ResearchDashboardResponse> dashboard(@RequestAttribute Long userId) {
    return ApiResponse.ok(researchService.dashboard(userId));
  }

  @GetMapping("/details")
  @Operation(summary = "Get detail list for a research dashboard card")
  public ApiResponse<ResearchDetailsResponse> details(
      @RequestAttribute Long userId,
      @RequestParam String type,
      @RequestParam(required = false) Integer limit,
      @RequestParam(required = false) Integer offset) {
    return ApiResponse.ok(researchService.details(userId, type, limit, offset));
  }

  @GetMapping("/sessions")
  @Operation(summary = "List research sessions")
  public ApiResponse<java.util.List<ResearchSessionDTO>> sessions(@RequestAttribute Long userId) {
    return ApiResponse.ok(researchService.sessions(userId));
  }

  @PostMapping("/sessions")
  @Operation(summary = "Create a research session")
  public ApiResponse<ResearchSessionDTO> createSession(@RequestAttribute Long userId, @Valid @RequestBody ResearchSessionCreateRequest body) {
    return ApiResponse.ok(researchService.createSession(userId, body));
  }

  @PutMapping("/sessions/{sessionId}")
  @Operation(summary = "Update a research session")
  public ApiResponse<ResearchSessionDTO> updateSession(
      @RequestAttribute Long userId,
      @PathVariable Long sessionId,
      @Valid @RequestBody ResearchSessionCreateRequest body) {
    return ApiResponse.ok(researchService.updateSession(userId, sessionId, body));
  }

  @PostMapping("/sessions/{sessionId}/activate")
  @Operation(summary = "Activate a research session")
  public ApiResponse<ResearchSessionDTO> activateSession(@RequestAttribute Long userId, @PathVariable Long sessionId) {
    return ApiResponse.ok(researchService.activateSession(userId, sessionId));
  }

  @PostMapping("/papers/{paperId}/summarize")
  @Operation(summary = "Summarize a paper")
  public ApiResponse<SummaryResponse> summarize(@RequestAttribute Long userId, @PathVariable Long paperId) {
    return ApiResponse.ok(researchService.summarize(userId, paperId));
  }

  @PostMapping("/papers/{paperId}/add-to-knowledge")
  @Operation(summary = "Add paper to knowledge base")
  public ApiResponse<AddToKnowledgeResponse> addToKnowledge(@RequestAttribute Long userId, @PathVariable Long paperId) {
    return ApiResponse.ok(researchService.addToKnowledge(userId, paperId));
  }

  @GetMapping("/mind-map")
  @Operation(summary = "Get research mind map")
  public ApiResponse<MindMapResponse> mindMap(@RequestAttribute Long userId) {
    return ApiResponse.ok(researchService.mindMap(userId));
  }
}
