package com.researchos.controller;

import com.researchos.dto.ApiDtos.SystemTimeResponse;
import com.researchos.service.SystemService;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System", description = "System metadata and time")
public class SystemController {
  private final SystemService systemService;

  public SystemController(SystemService systemService) {
    this.systemService = systemService;
  }

  @GetMapping("/time")
  @Operation(summary = "Get current server time in Asia/Shanghai")
  public ApiResponse<SystemTimeResponse> time() {
    return ApiResponse.ok(systemService.time());
  }
}
