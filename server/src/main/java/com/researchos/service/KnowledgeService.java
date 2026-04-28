package com.researchos.service;

import com.researchos.dto.ApiDtos.*;
import com.researchos.support.ApiException;
import com.researchos.support.Db;
import com.researchos.support.DtoMapper;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeService {
  private final JdbcTemplate jdbc;
  private final AiGateway aiGateway;

  public KnowledgeService(JdbcTemplate jdbc, AiGateway aiGateway) {
    this.jdbc = jdbc;
    this.aiGateway = aiGateway;
  }

  public List<FolderDTO> folders(Long userId) {
    return jdbc.query("""
        SELECT f.*, COUNT(kf.id) AS file_count
        FROM knowledge_folders f LEFT JOIN knowledge_files kf ON kf.folder_id = f.id
        WHERE f.user_id = ?
        GROUP BY f.id
        ORDER BY f.created_at DESC
        """, (rs, rowNum) -> DtoMapper.folder(Db.row(rs)), userId);
  }

  @Transactional
  public FolderDTO createFolder(Long userId, FolderRequest request) {
    try {
      jdbc.update("INSERT INTO knowledge_folders (user_id, name) VALUES (?, ?)", userId, request.name());
      return folderById(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class), userId);
    } catch (DataIntegrityViolationException ex) {
      throw new ApiException(HttpStatus.CONFLICT, "文件夹名称已存在");
    }
  }

  @Transactional
  public FolderDTO renameFolder(Long userId, Long folderId, FolderRequest request) {
    int updated = jdbc.update("UPDATE knowledge_folders SET name = ? WHERE id = ? AND user_id = ?", request.name(), folderId, userId);
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "文件夹不存在");
    return folderById(folderId, userId);
  }

  @Transactional
  public DeleteResponse deleteFolder(Long userId, Long folderId) {
    Integer fileCount = jdbc.queryForObject("SELECT COUNT(*) FROM knowledge_files WHERE folder_id = ?", Integer.class, folderId);
    if (fileCount != null && fileCount > 0) {
      throw new ApiException(HttpStatus.CONFLICT, "文件夹下仍有文件，请先删除文件");
    }
    int deleted = jdbc.update("DELETE FROM knowledge_folders WHERE id = ? AND user_id = ?", folderId, userId);
    if (deleted == 0) throw new ApiException(HttpStatus.NOT_FOUND, "文件夹不存在");
    return new DeleteResponse(true);
  }

  public List<KnowledgeFileDTO> files(Long userId) {
    return jdbc.query("""
        SELECT kf.*, f.name AS folder_name
        FROM knowledge_files kf JOIN knowledge_folders f ON f.id = kf.folder_id
        WHERE kf.user_id = ?
        ORDER BY kf.created_at DESC
        """, (rs, rowNum) -> DtoMapper.knowledgeFile(Db.row(rs)), userId);
  }

  @Transactional
  public KnowledgeFileDTO createFile(Long userId, KnowledgeFileRequest request) {
    Long folderId = request.folderId() == null ? ensureDefaultFolder(userId) : request.folderId();
    ensureFolderOwned(userId, folderId);
    String type = request.name().contains(".") ? request.name().substring(request.name().lastIndexOf('.') + 1).toUpperCase() : "FILE";
    jdbc.update("""
        INSERT INTO knowledge_files (user_id, folder_id, name, file_type, source_type, status)
        VALUES (?, ?, ?, ?, ?, ?)
        """, userId, folderId, request.name(), type, "upload", "INDEXED");
    Long fileId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    String content = request.content() == null || request.content().isBlank() ? request.name() : request.content();
    jdbc.update("INSERT INTO knowledge_chunks (file_id, chunk_index, content) VALUES (?, ?, ?)", fileId, 0, content);
    return fileById(fileId, userId);
  }

  @Transactional
  public DeleteResponse deleteFile(Long userId, Long fileId) {
    int deleted = jdbc.update("DELETE FROM knowledge_files WHERE id = ? AND user_id = ?", fileId, userId);
    if (deleted == 0) throw new ApiException(HttpStatus.NOT_FOUND, "文件不存在");
    return new DeleteResponse(true);
  }

  @Transactional
  public BatchDeleteResponse batchDelete(Long userId, BatchDeleteRequest request) {
    int deleted = 0;
    for (Long fileId : request.ids()) {
      deleted += jdbc.update("DELETE FROM knowledge_files WHERE id = ? AND user_id = ?", fileId, userId);
    }
    return new BatchDeleteResponse(deleted);
  }

  public KnowledgeSearchResponse search(Long userId, KnowledgeSearchRequest request) {
    List<KnowledgeSearchMatch> matches = jdbc.query("""
        SELECT kf.id AS file_id, kf.name, kc.chunk_index, kc.content,
               MATCH(kc.content) AGAINST (? IN NATURAL LANGUAGE MODE) AS score
        FROM knowledge_chunks kc
        JOIN knowledge_files kf ON kf.id = kc.file_id
        WHERE kf.user_id = ? AND (MATCH(kc.content) AGAINST (? IN NATURAL LANGUAGE MODE) OR kc.content LIKE CONCAT('%', ?, '%'))
        ORDER BY score DESC, kf.created_at DESC
        LIMIT 20
        """, (rs, rowNum) -> DtoMapper.knowledgeMatch(Db.row(rs)), request.queryText(), userId, request.queryText(), request.queryText());
    return new KnowledgeSearchResponse(matches);
  }

  @Transactional
  public KnowledgeAskResponse ask(Long userId, KnowledgeAskRequest request) {
    KnowledgeSearchResponse search = search(userId, new KnowledgeSearchRequest(request.question()));
    String context = search.matches().stream().limit(5).map(KnowledgeSearchMatch::content).reduce("", (a, b) -> a + "\n\n" + b);
    if (context.isBlank()) {
      throw new ApiException(HttpStatus.NOT_FOUND, "知识库中未找到可用于回答的内容");
    }
    String answer = aiGateway.complete("你是知识库问答助手。只能基于给定上下文回答，输出 Markdown。", "上下文：\n" + context + "\n\n问题：" + request.question());
    jdbc.update("INSERT INTO knowledge_qa_records (user_id, question, answer_md, model_name) VALUES (?, ?, ?, ?)",
        userId, request.question(), answer, aiGateway.modelName());
    return new KnowledgeAskResponse(answer, search.matches());
  }

  public KnowledgeSummaryResponse summarize(Long userId) {
    List<String> chunks = jdbc.query("""
        SELECT kc.content
        FROM knowledge_chunks kc JOIN knowledge_files kf ON kf.id = kc.file_id
        WHERE kf.user_id = ?
        ORDER BY kf.created_at DESC
        LIMIT 20
        """, (rs, rowNum) -> rs.getString(1), userId);
    if (chunks.isEmpty()) {
      throw new ApiException(HttpStatus.NOT_FOUND, "知识库暂无可总结内容");
    }
    String answer = aiGateway.complete("你是知识库总结助手，输出 Markdown。", "请总结以下知识库内容：\n" + String.join("\n\n", chunks));
    return new KnowledgeSummaryResponse(answer);
  }

  private Long ensureDefaultFolder(Long userId) {
    List<Long> ids = jdbc.query("SELECT id FROM knowledge_folders WHERE user_id = ? ORDER BY id LIMIT 1", (rs, rowNum) -> rs.getLong(1), userId);
    if (!ids.isEmpty()) return ids.get(0);
    jdbc.update("INSERT INTO knowledge_folders (user_id, name) VALUES (?, ?)", userId, "默认知识库");
    return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
  }

  private void ensureFolderOwned(Long userId, Long folderId) {
    Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM knowledge_folders WHERE id = ? AND user_id = ?", Integer.class, folderId, userId);
    if (count == null || count == 0) throw new ApiException(HttpStatus.NOT_FOUND, "文件夹不存在");
  }

  private FolderDTO folderById(Long folderId, Long userId) {
    List<FolderDTO> rows = jdbc.query("""
        SELECT f.*, COUNT(kf.id) AS file_count
        FROM knowledge_folders f LEFT JOIN knowledge_files kf ON kf.folder_id = f.id
        WHERE f.id = ? AND f.user_id = ?
        GROUP BY f.id
        """, (rs, rowNum) -> DtoMapper.folder(Db.row(rs)), folderId, userId);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "文件夹不存在");
    return rows.get(0);
  }

  private KnowledgeFileDTO fileById(Long fileId, Long userId) {
    List<KnowledgeFileDTO> rows = jdbc.query("""
        SELECT kf.*, f.name AS folder_name
        FROM knowledge_files kf JOIN knowledge_folders f ON f.id = kf.folder_id
        WHERE kf.id = ? AND kf.user_id = ?
        """, (rs, rowNum) -> DtoMapper.knowledgeFile(Db.row(rs)), fileId, userId);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "文件不存在");
    return rows.get(0);
  }
}
