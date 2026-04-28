package com.researchos.controller;

import com.researchos.dto.ApiDtos.HealthResponse;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Health", description = "Service health checks")
public class HealthController {
  @GetMapping("/health")
  @Operation(summary = "Health check")
  public ApiResponse<HealthResponse> health() {
    return ApiResponse.ok(new HealthResponse("UP"));
  }
}
