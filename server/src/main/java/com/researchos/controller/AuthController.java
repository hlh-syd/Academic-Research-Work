package com.researchos.controller;

import com.researchos.dto.ApiDtos.*;
import com.researchos.service.AuthService;
import com.researchos.service.AuthService.AvatarFile;
import com.researchos.support.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Auth", description = "Login, JWT authentication, profile, avatar, and third-party account binding")
public class AuthController {
  private final AuthService authService;

  public AuthController(AuthService authService) {
    this.authService = authService;
  }

  @PostMapping("/auth/login")
  @Operation(summary = "Login with account and password")
  public ApiResponse<LoginResponse> login(@Valid @RequestBody UserDTO body) {
    return ApiResponse.ok(authService.login(body));
  }

  @PostMapping("/auth/logout")
  @Operation(summary = "Logout current session")
  public ApiResponse<LogoutResponse> logout() {
    return ApiResponse.ok(new LogoutResponse(true));
  }

  @GetMapping("/me")
  @Operation(summary = "Get current user profile")
  public ApiResponse<MeResponse> me(@RequestAttribute Long userId) {
    return ApiResponse.ok(authService.me(userId));
  }

  @PutMapping("/me/profile")
  @Operation(summary = "Update current user profile")
  public ApiResponse<MeResponse> updateProfile(@RequestAttribute Long userId, @Valid @RequestBody ProfileUpdateRequest body) {
    return ApiResponse.ok(authService.updateProfile(userId, body));
  }

  @GetMapping("/me/preferences")
  @Operation(summary = "Get current user preferences")
  public ApiResponse<UserPreferenceDTO> preferences(@RequestAttribute Long userId) {
    return ApiResponse.ok(authService.preferences(userId));
  }

  @PutMapping("/me/preferences")
  @Operation(summary = "Update current user preferences")
  public ApiResponse<UserPreferenceDTO> updatePreferences(@RequestAttribute Long userId, @Valid @RequestBody PreferenceUpdateRequest body) {
    return ApiResponse.ok(authService.updatePreferences(userId, body));
  }

  @PostMapping("/me/password")
  @Operation(summary = "Change current user password")
  public ApiResponse<PasswordChangeResponse> changePassword(@RequestAttribute Long userId, @Valid @RequestBody PasswordChangeRequest body) {
    return ApiResponse.ok(authService.changePassword(userId, body));
  }

  @PostMapping("/me/avatar")
  @Operation(summary = "Upload current user avatar", description = "Stores the avatar on local disk, limits file size to 1MB, and persists avatar_url plus avatar_path in MySQL.")
  public ApiResponse<AvatarResponse> avatar(@RequestAttribute Long userId, @RequestPart("file") MultipartFile file) {
    return ApiResponse.ok(authService.saveAvatar(userId, file));
  }

  @GetMapping("/public/users/{targetUserId}/avatar")
  @Operation(summary = "Read user avatar by database URL", description = "Looks up avatar_path from MySQL by user ID, then streams the local file. The filesystem path is never exposed.")
  public ResponseEntity<Resource> avatarImage(@PathVariable Long targetUserId) {
    AvatarFile avatar = authService.loadAvatar(targetUserId);
    return ResponseEntity.ok()
        .contentType(avatar.mediaType())
        .contentLength(avatar.contentLength())
        .cacheControl(CacheControl.noCache())
        .body(avatar.resource());
  }

  @PostMapping("/me/oauth/{provider}")
  @Operation(summary = "Bind WeChat or Feishu account")
  public ApiResponse<OAuthAccountDTO> linkOauth(@RequestAttribute Long userId, @PathVariable String provider, @Valid @RequestBody OAuthLinkRequest body) {
    return ApiResponse.ok(authService.linkOauth(userId, provider, body));
  }
}

