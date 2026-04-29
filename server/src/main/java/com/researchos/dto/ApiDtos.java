package com.researchos.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class ApiDtos {
  private ApiDtos() {}

  @Schema(name = "UserDTO", description = "Login credentials")
  public record UserDTO(
      @Schema(example = "admin") @NotBlank @Size(max = 64) String username,
      @Schema(example = "admin123") @NotBlank @Size(min = 6, max = 128) String password
  ) {}

  public record UserProfileDTO(
      Long id,
      String username,
      String displayName,
      String email,
      String role,
      String status,
      String avatarUrl,
      String bio,
      String researchDirection
  ) {}

  public record OAuthAccountDTO(String provider, String externalUserId, String displayName, String linkedAt) {}

  public record MeResponse(UserProfileDTO profile, List<OAuthAccountDTO> oauthAccounts) {}

  public record LoginResponse(String token, MeResponse user) {}

  public record LogoutResponse(boolean loggedOut) {}

  public record ProfileUpdateRequest(
      @NotBlank @Size(max = 100) String displayName,
      @Size(max = 5000) String bio,
      @Size(max = 500) String avatarUrl
  ) {}

  public record OAuthLinkRequest(
      @Size(max = 128) String externalUserId,
      @Size(max = 128) String displayName
  ) {}

  public record AvatarResponse(String avatarUrl, Long maxBytes) {}

  public record UserPreferenceDTO(
      Long userId,
      String theme,
      Boolean notificationsEnabled,
      String timezone,
      String updatedAt
  ) {}

  public record PreferenceUpdateRequest(
      @Size(max = 16) String theme,
      Boolean notificationsEnabled
  ) {}

  public record PasswordChangeRequest(
      @NotBlank @Size(min = 6, max = 128) String currentPassword,
      @NotBlank @Size(min = 6, max = 128) String newPassword
  ) {}

  public record PasswordChangeResponse(boolean changed) {}

  public record NotificationDTO(
      Long id,
      String type,
      String title,
      String content,
      Boolean read,
      String readAt,
      String route,
      String payloadRef,
      String payloadJson,
      String createdAt
  ) {}

  public record NotificationListResponse(List<NotificationDTO> items, Integer unreadCount) {}

  public record NotificationReadResponse(Long id, Boolean read, Integer unreadCount) {}

  public record NotificationReadAllResponse(Integer updated, Integer unreadCount) {}

  public record SystemTimeResponse(Long epochMillis, String isoTime, String timezone, String displayTime) {}

  public record HealthResponse(String status) {}

  public record DeleteResponse(boolean deleted) {}

  public record BatchDeleteRequest(@NotEmpty List<@NotNull Long> ids) {}

  public record BatchDeleteResponse(int deleted) {}

  public record FolderRequest(@NotBlank @Size(max = 128) String name) {}

  public record FolderDTO(Long id, String name, Integer fileCount, String createdAt, String updatedAt) {}

  public record KnowledgeFileRequest(
      @NotBlank @Size(max = 255) String name,
      Long folderId,
      @Size(max = 200000) String content
  ) {}

  public record KnowledgeFileDTO(
      Long id,
      Long folderId,
      String folderName,
      String name,
      String fileType,
      String storagePath,
      String sourceType,
      String sourceRef,
      String status,
      String createdAt,
      String updatedAt
  ) {}

  public record KnowledgeSearchRequest(@NotBlank @Size(max = 500) String queryText) {}

  public record KnowledgeSearchMatch(Long fileId, String name, Integer chunkIndex, String content, BigDecimal score) {}

  public record KnowledgeSearchResponse(List<KnowledgeSearchMatch> matches) {}

  public record KnowledgeAskRequest(@NotBlank @Size(max = 2000) String question) {}

  public record KnowledgeAskResponse(String answerMd, List<KnowledgeSearchMatch> matches) {}

  public record KnowledgeSummaryResponse(String summaryMd) {}

  public record ResearchSearchRequest(
      @NotBlank @Size(max = 500) String queryText,
      Long sessionId
  ) {}

  public record PaperDTO(
      Long id,
      String title,
      String authors,
      String source,
      String journal,
      Integer publishYear,
      String doi,
      String url,
      String abstractText,
      String status,
      String createdAt
  ) {}

  public record ResearchSearchHistoryDTO(Long id, String queryText, String source, Integer resultCount, String createdAt) {}

  public record ResearchSessionDTO(
      Long id,
      String title,
      Integer dateRangeDays,
      String keywordFilter,
      Boolean active,
      String lastSearchAt,
      String createdAt,
      String updatedAt
  ) {}

  public record ResearchSearchResponse(Long searchId, Long sessionId, List<PaperDTO> papers) {}

  public record ResearchPreviewDTO(Long id, String title, String subtitle, String meta, String createdAt) {}

  public record ResearchCardDTO(String key, String label, Long count, List<ResearchPreviewDTO> preview) {}

  public record ResearchDashboardResponse(
      ResearchSessionDTO activeSession,
      List<ResearchSessionDTO> sessions,
      List<ResearchCardDTO> cards,
      List<ResearchSearchHistoryDTO> searches,
      List<PaperDTO> papers,
      List<MindMapNodeDTO> mindMapNodes
  ) {}

  public record ResearchSessionCreateRequest(
      @Size(max = 255) String title,
      @Min(0) @Max(365) Integer dateRangeDays,
      @Size(max = 255) String keywordFilter,
      Boolean activate
  ) {}

  public record ResearchDetailsResponse(String type, Long total, List<ResearchPreviewDTO> items) {}

  public record SummaryResponse(Long paperId, String summaryMd) {}

  public record AddToKnowledgeResponse(Long fileId, Long folderId) {}

  public record MindMapNodeDTO(Long id, String label, String nodeType, Long parentId, BigDecimal weight, String createdAt) {}

  public record MindMapResponse(Long sessionId, List<MindMapNodeDTO> nodes) {}

  public record WebSearchRequest(
      @NotBlank @Size(max = 32) String source,
      @NotBlank @Size(max = 500) String queryText
  ) {}

  public record WebSearchResponse(Long searchId, String source, String queryText, String resultMd) {}

  public record WebSearchHistoryDTO(Long id, String source, String queryText, String resultMd, Boolean saved, String createdAt) {}

  public record SaveMarkdownResponse(boolean saved) {}

  public record AiToolDTO(Long id, String name, String description, String url, String category, Boolean enabled, Integer sortNo) {}

  public record PromptOptimizeRequest(@NotBlank @Size(max = 10000) String originalPrompt) {}

  public record PromptOptimizeResponse(String optimizedPrompt) {}

  public record BioAskRequest(@NotBlank @Size(max = 4000) String question) {}

  public record BioAskResponse(String answerMd) {}

  public record PlannerTaskRequest(@NotBlank @Size(max = 255) String title) {}

  public record PlannerTaskUpdateRequest(@Size(max = 255) String title, Boolean done) {}

  public record PlannerTaskDTO(Long id, String title, Boolean done, String dueDate, Integer sortNo, String createdAt, String updatedAt) {}

  public record FocusStartRequest(@Min(60) @Max(86400) Integer plannedSeconds) {}

  public record FocusFinishRequest(@Min(0) @Max(86400) Integer actualSeconds) {}

  public record FocusSessionDTO(Long id, String mode, Integer plannedSeconds, Integer actualSeconds, String startedAt, String endedAt, String status) {}

  public record CheckinRequest(@PastOrPresent LocalDate checkinDate, @Size(max = 500) String note) {}

  public record CheckinDTO(Long id, String checkinDate, String note, String createdAt) {}

  public record BaziRequest(@NotBlank @Size(max = 64) String birthDate) {}

  public record RelaxResponse(String result) {}
}


