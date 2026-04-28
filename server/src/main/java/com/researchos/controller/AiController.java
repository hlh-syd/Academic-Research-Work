package com.researchos.controller;

import com.researchos.dto.ApiDtos.*;
import com.researchos.service.AiService;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "AI", description = "AI tool list, prompt optimization, and biomedical assistant")
public class AiController {
  private final AiService aiService;

  public AiController(AiService aiService) {
    this.aiService = aiService;
  }

  @GetMapping("/ai-tools")
  @Operation(summary = "List enabled AI tools")
  public ApiResponse<List<AiToolDTO>> tools() {
    return ApiResponse.ok(aiService.tools());
  }

  @PostMapping("/ai/prompt/optimize")
  @Operation(summary = "Optimize an academic prompt")
  public ApiResponse<PromptOptimizeResponse> optimize(@RequestAttribute Long userId, @Valid @RequestBody PromptOptimizeRequest body) {
    return ApiResponse.ok(aiService.optimizePrompt(userId, body));
  }

  @PostMapping("/ai/bio/ask")
  @Operation(summary = "Ask the biomedical assistant")
  public ApiResponse<BioAskResponse> bio(@RequestAttribute Long userId, @Valid @RequestBody BioAskRequest body) {
    return ApiResponse.ok(aiService.askBio(userId, body));
  }
}
