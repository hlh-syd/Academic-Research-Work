package com.researchos.controller;

import com.researchos.dto.ApiDtos.*;
import com.researchos.service.PlannerService;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/planner")
@Tag(name = "Planner", description = "Tasks, focus sessions, and check-ins")
public class PlannerController {
  private final PlannerService plannerService;

  public PlannerController(PlannerService plannerService) {
    this.plannerService = plannerService;
  }

  @GetMapping("/tasks")
  @Operation(summary = "List planner tasks")
  public ApiResponse<List<PlannerTaskDTO>> tasks(@RequestAttribute Long userId) {
    return ApiResponse.ok(plannerService.tasks(userId));
  }

  @PostMapping("/tasks")
  @Operation(summary = "Create planner task")
  public ApiResponse<PlannerTaskDTO> createTask(@RequestAttribute Long userId, @Valid @RequestBody PlannerTaskRequest body) {
    return ApiResponse.ok(plannerService.createTask(userId, body));
  }

  @PutMapping("/tasks/{taskId}")
  @Operation(summary = "Update planner task")
  public ApiResponse<PlannerTaskDTO> updateTask(@RequestAttribute Long userId, @PathVariable Long taskId, @Valid @RequestBody PlannerTaskUpdateRequest body) {
    return ApiResponse.ok(plannerService.updateTask(userId, taskId, body));
  }

  @DeleteMapping("/tasks/{taskId}")
  @Operation(summary = "Delete planner task")
  public ApiResponse<DeleteResponse> deleteTask(@RequestAttribute Long userId, @PathVariable Long taskId) {
    return ApiResponse.ok(plannerService.deleteTask(userId, taskId));
  }

  @PostMapping("/focus/start")
  @Operation(summary = "Start focus session")
  public ApiResponse<FocusSessionDTO> startFocus(@RequestAttribute Long userId, @Valid @RequestBody FocusStartRequest body) {
    return ApiResponse.ok(plannerService.startFocus(userId, body));
  }

  @PostMapping("/focus/{sessionId}/finish")
  @Operation(summary = "Finish focus session")
  public ApiResponse<FocusSessionDTO> finishFocus(@RequestAttribute Long userId, @PathVariable Long sessionId, @Valid @RequestBody FocusFinishRequest body) {
    return ApiResponse.ok(plannerService.finishFocus(userId, sessionId, body));
  }

  @PostMapping("/checkins")
  @Operation(summary = "Create or update daily check-in")
  public ApiResponse<CheckinDTO> checkin(@RequestAttribute Long userId, @Valid @RequestBody CheckinRequest body) {
    return ApiResponse.ok(plannerService.checkin(userId, body));
  }

  @GetMapping("/checkins")
  @Operation(summary = "List check-ins")
  public ApiResponse<List<CheckinDTO>> checkins(@RequestAttribute Long userId) {
    return ApiResponse.ok(plannerService.checkins(userId));
  }
}
