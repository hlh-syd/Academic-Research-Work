package com.researchos.controller;

import com.researchos.dto.ApiDtos.NotificationListResponse;
import com.researchos.dto.ApiDtos.NotificationReadAllResponse;
import com.researchos.dto.ApiDtos.NotificationReadResponse;
import com.researchos.service.NotificationService;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications", description = "User notification center")
public class NotificationController {
  private final NotificationService notificationService;

  public NotificationController(NotificationService notificationService) {
    this.notificationService = notificationService;
  }

  @GetMapping
  @Operation(summary = "List notifications with unread count")
  public ApiResponse<NotificationListResponse> list(@RequestAttribute Long userId) {
    return ApiResponse.ok(notificationService.list(userId));
  }

  @PostMapping("/{notificationId}/read")
  @Operation(summary = "Mark a notification as read")
  public ApiResponse<NotificationReadResponse> markRead(@RequestAttribute Long userId, @PathVariable Long notificationId) {
    return ApiResponse.ok(notificationService.markRead(userId, notificationId));
  }

  @PostMapping("/read-all")
  @Operation(summary = "Mark all notifications as read")
  public ApiResponse<NotificationReadAllResponse> markAllRead(@RequestAttribute Long userId) {
    return ApiResponse.ok(notificationService.markAllRead(userId));
  }
}
