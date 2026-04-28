package com.researchos.controller;

import com.researchos.dto.ApiDtos.*;
import com.researchos.service.RelaxService;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/relax")
@Tag(name = "Relax", description = "Relaxation helpers")
public class RelaxController {
  private final RelaxService relaxService;

  public RelaxController(RelaxService relaxService) {
    this.relaxService = relaxService;
  }

  @PostMapping("/bazi")
  @Operation(summary = "Run lightweight birth-date analysis")
  public ApiResponse<RelaxResponse> bazi(@RequestAttribute Long userId, @Valid @RequestBody BaziRequest body) {
    return ApiResponse.ok(relaxService.bazi(userId, body));
  }

  @PostMapping("/food")
  @Operation(summary = "Generate meal suggestion")
  public ApiResponse<RelaxResponse> food(@RequestAttribute Long userId) {
    return ApiResponse.ok(relaxService.food(userId));
  }
}
