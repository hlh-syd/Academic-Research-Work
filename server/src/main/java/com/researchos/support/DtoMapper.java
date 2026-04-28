package com.researchos.support;

import com.researchos.dto.ApiDtos.*;
import java.math.BigDecimal;
import java.util.Map;

public final class DtoMapper {
  private DtoMapper() {}

  public static UserProfileDTO userProfile(Map<String, Object> row) {
    return new UserProfileDTO(
        longValue(row.get("id")),
        string(row.get("username")),
        string(row.get("displayName")),
        string(row.get("email")),
        string(row.get("role")),
        string(row.get("status")),
        string(row.get("avatarUrl")),
        string(row.get("bio")),
        string(row.get("researchDirection"))
    );
  }

  public static OAuthAccountDTO oauth(Map<String, Object> row) {
    return new OAuthAccountDTO(string(row.get("provider")), string(row.get("externalUserId")), string(row.get("displayName")), string(row.get("linkedAt")));
  }

  public static FolderDTO folder(Map<String, Object> row) {
    return new FolderDTO(longValue(row.get("id")), string(row.get("name")), intValue(row.get("fileCount")), string(row.get("createdAt")), string(row.get("updatedAt")));
  }

  public static KnowledgeFileDTO knowledgeFile(Map<String, Object> row) {
    return new KnowledgeFileDTO(
        longValue(row.get("id")),
        longValue(row.get("folderId")),
        string(row.get("folderName")),
        string(row.get("name")),
        string(row.get("fileType")),
        string(row.get("storagePath")),
        string(row.get("sourceType")),
        string(row.get("sourceRef")),
        string(row.get("status")),
        string(row.get("createdAt")),
        string(row.get("updatedAt"))
    );
  }

  public static KnowledgeSearchMatch knowledgeMatch(Map<String, Object> row) {
    return new KnowledgeSearchMatch(longValue(row.get("fileId")), string(row.get("name")), intValue(row.get("chunkIndex")), string(row.get("content")), decimal(row.get("score")));
  }

  public static PaperDTO paper(Map<String, Object> row) {
    return new PaperDTO(
        longValue(row.get("id")),
        string(row.get("title")),
        string(row.get("authors")),
        string(row.get("source")),
        string(row.get("journal")),
        intValue(row.get("publishYear")),
        string(row.get("doi")),
        string(row.get("url")),
        string(row.get("abstractText")),
        string(row.get("status")),
        string(row.get("createdAt"))
    );
  }

  public static ResearchSearchHistoryDTO researchSearch(Map<String, Object> row) {
    return new ResearchSearchHistoryDTO(longValue(row.get("id")), string(row.get("queryText")), string(row.get("source")), intValue(row.get("resultCount")), string(row.get("createdAt")));
  }

  public static MindMapNodeDTO mindMapNode(Map<String, Object> row) {
    return new MindMapNodeDTO(longValue(row.get("id")), string(row.get("label")), string(row.get("nodeType")), longValue(row.get("parentId")), decimal(row.get("weight")), string(row.get("createdAt")));
  }

  public static WebSearchHistoryDTO webSearch(Map<String, Object> row) {
    return new WebSearchHistoryDTO(longValue(row.get("id")), string(row.get("source")), string(row.get("queryText")), string(row.get("resultMd")), bool(row.get("saved")), string(row.get("createdAt")));
  }

  public static AiToolDTO tool(Map<String, Object> row) {
    return new AiToolDTO(longValue(row.get("id")), string(row.get("name")), string(row.get("description")), string(row.get("url")), string(row.get("category")), bool(row.get("enabled")), intValue(row.get("sortNo")));
  }

  public static PlannerTaskDTO task(Map<String, Object> row) {
    return new PlannerTaskDTO(longValue(row.get("id")), string(row.get("title")), bool(row.get("done")), string(row.get("dueDate")), intValue(row.get("sortNo")), string(row.get("createdAt")), string(row.get("updatedAt")));
  }

  public static FocusSessionDTO focus(Map<String, Object> row) {
    return new FocusSessionDTO(longValue(row.get("id")), string(row.get("mode")), intValue(row.get("plannedSeconds")), intValue(row.get("actualSeconds")), string(row.get("startedAt")), string(row.get("endedAt")), string(row.get("status")));
  }

  public static CheckinDTO checkin(Map<String, Object> row) {
    return new CheckinDTO(longValue(row.get("id")), string(row.get("checkinDate")), string(row.get("note")), string(row.get("createdAt")));
  }

  public static Long longValue(Object value) {
    if (value == null) return null;
    if (value instanceof Number n) return n.longValue();
    return Long.parseLong(String.valueOf(value));
  }

  public static Integer intValue(Object value) {
    if (value == null) return null;
    if (value instanceof Number n) return n.intValue();
    return Integer.parseInt(String.valueOf(value));
  }

  public static Boolean bool(Object value) {
    if (value == null) return null;
    if (value instanceof Boolean b) return b;
    if (value instanceof Number n) return n.intValue() != 0;
    return Boolean.parseBoolean(String.valueOf(value));
  }

  public static BigDecimal decimal(Object value) {
    if (value == null) return null;
    if (value instanceof BigDecimal b) return b;
    if (value instanceof Number n) return BigDecimal.valueOf(n.doubleValue());
    return new BigDecimal(String.valueOf(value));
  }

  public static String string(Object value) {
    return value == null ? null : String.valueOf(value);
  }
}
