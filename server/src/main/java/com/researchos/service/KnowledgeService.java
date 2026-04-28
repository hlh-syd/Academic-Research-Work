package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.researchos.dto.ApiDtos.*;
import com.researchos.entity.*;
import com.researchos.mapper.*;
import com.researchos.support.ApiException;
import com.researchos.support.DtoMapper;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class KnowledgeService {
  private final KnowledgeFolderMapper knowledgeFolderMapper;
  private final KnowledgeFileMapper knowledgeFileMapper;
  private final KnowledgeChunkMapper knowledgeChunkMapper;
  private final KnowledgeQaRecordMapper knowledgeQaRecordMapper;
  private final AiGateway aiGateway;

  public KnowledgeService(
      KnowledgeFolderMapper knowledgeFolderMapper,
      KnowledgeFileMapper knowledgeFileMapper,
      KnowledgeChunkMapper knowledgeChunkMapper,
      KnowledgeQaRecordMapper knowledgeQaRecordMapper,
      AiGateway aiGateway) {
    this.knowledgeFolderMapper = knowledgeFolderMapper;
    this.knowledgeFileMapper = knowledgeFileMapper;
    this.knowledgeChunkMapper = knowledgeChunkMapper;
    this.knowledgeQaRecordMapper = knowledgeQaRecordMapper;
    this.aiGateway = aiGateway;
  }

  public List<FolderDTO> folders(Long userId) {
    return knowledgeFolderMapper.listWithFileCount(userId).stream()
        .map(map -> new FolderDTO(
            DtoMapper.longValue(map.get("id")),
            DtoMapper.string(map.get("name")),
            DtoMapper.intValue(map.get("fileCount")),
            DtoMapper.string(map.get("createdAt")),
            DtoMapper.string(map.get("updatedAt"))))
        .toList();
  }

  @Transactional
  public FolderDTO createFolder(Long userId, FolderRequest request) {
    try {
      KnowledgeFolderEntity entity = new KnowledgeFolderEntity();
      entity.setUserId(userId);
      entity.setName(request.name());
      knowledgeFolderMapper.insert(entity);
      return folderById(entity.getId(), userId);
    } catch (DataIntegrityViolationException ex) {
      throw new ApiException(HttpStatus.CONFLICT, "Folder name already exists");
    }
  }

  @Transactional
  public FolderDTO renameFolder(Long userId, Long folderId, FolderRequest request) {
    int updated = knowledgeFolderMapper.update(
        null,
        new LambdaUpdateWrapper<KnowledgeFolderEntity>()
            .set(KnowledgeFolderEntity::getName, request.name())
            .eq(KnowledgeFolderEntity::getId, folderId)
            .eq(KnowledgeFolderEntity::getUserId, userId));
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "Folder not found");
    return folderById(folderId, userId);
  }

  @Transactional
  public DeleteResponse deleteFolder(Long userId, Long folderId) {
    long fileCount = knowledgeFileMapper.selectCount(new LambdaQueryWrapper<KnowledgeFileEntity>()
        .eq(KnowledgeFileEntity::getFolderId, folderId));
    if (fileCount > 0) {
      throw new ApiException(HttpStatus.CONFLICT, "Folder is not empty");
    }
    int deleted = knowledgeFolderMapper.delete(new LambdaQueryWrapper<KnowledgeFolderEntity>()
        .eq(KnowledgeFolderEntity::getId, folderId)
        .eq(KnowledgeFolderEntity::getUserId, userId));
    if (deleted == 0) throw new ApiException(HttpStatus.NOT_FOUND, "Folder not found");
    return new DeleteResponse(true);
  }

  public List<KnowledgeFileDTO> files(Long userId) {
    return knowledgeFileMapper.listWithFolderName(userId).stream()
        .map(map -> new KnowledgeFileDTO(
            DtoMapper.longValue(map.get("id")),
            DtoMapper.longValue(map.get("folderId")),
            DtoMapper.string(map.get("folderName")),
            DtoMapper.string(map.get("name")),
            DtoMapper.string(map.get("fileType")),
            DtoMapper.string(map.get("storagePath")),
            DtoMapper.string(map.get("sourceType")),
            DtoMapper.string(map.get("sourceRef")),
            DtoMapper.string(map.get("status")),
            DtoMapper.string(map.get("createdAt")),
            DtoMapper.string(map.get("updatedAt"))))
        .toList();
  }

  @Transactional
  public KnowledgeFileDTO createFile(Long userId, KnowledgeFileRequest request) {
    Long folderId = request.folderId() == null ? ensureDefaultFolder(userId) : request.folderId();
    ensureFolderOwned(userId, folderId);
    String type = request.name().contains(".") ? request.name().substring(request.name().lastIndexOf('.') + 1).toUpperCase() : "FILE";

    KnowledgeFileEntity file = new KnowledgeFileEntity();
    file.setUserId(userId);
    file.setFolderId(folderId);
    file.setName(request.name());
    file.setFileType(type);
    file.setSourceType("upload");
    file.setStatus("INDEXED");
    knowledgeFileMapper.insert(file);

    KnowledgeChunkEntity chunk = new KnowledgeChunkEntity();
    chunk.setFileId(file.getId());
    chunk.setChunkIndex(0);
    chunk.setContent(request.content() == null || request.content().isBlank() ? request.name() : request.content());
    knowledgeChunkMapper.insert(chunk);
    return fileById(file.getId(), userId);
  }

  @Transactional
  public DeleteResponse deleteFile(Long userId, Long fileId) {
    int deleted = knowledgeFileMapper.delete(new LambdaQueryWrapper<KnowledgeFileEntity>()
        .eq(KnowledgeFileEntity::getId, fileId)
        .eq(KnowledgeFileEntity::getUserId, userId));
    if (deleted == 0) throw new ApiException(HttpStatus.NOT_FOUND, "File not found");
    return new DeleteResponse(true);
  }

  @Transactional
  public BatchDeleteResponse batchDelete(Long userId, BatchDeleteRequest request) {
    int deleted = knowledgeFileMapper.delete(new LambdaQueryWrapper<KnowledgeFileEntity>()
        .in(KnowledgeFileEntity::getId, request.ids())
        .eq(KnowledgeFileEntity::getUserId, userId));
    return new BatchDeleteResponse(deleted);
  }

  public KnowledgeSearchResponse search(Long userId, KnowledgeSearchRequest request) {
    List<KnowledgeSearchMatch> matches = knowledgeChunkMapper.searchMatches(userId, request.queryText()).stream()
        .map(DtoMapper::knowledgeMatch)
        .toList();
    return new KnowledgeSearchResponse(matches);
  }

  @Transactional
  public KnowledgeAskResponse ask(Long userId, KnowledgeAskRequest request) {
    KnowledgeSearchResponse search = search(userId, new KnowledgeSearchRequest(request.question()));
    String context = search.matches().stream().limit(5).map(KnowledgeSearchMatch::content).reduce("", (a, b) -> a + "\n\n" + b);
    if (context.isBlank()) throw new ApiException(HttpStatus.NOT_FOUND, "No relevant knowledge found");
    String answer = aiGateway.complete(
        "You are a knowledge base QA assistant. Answer only from supplied context, in Markdown.",
        "Context:\n" + context + "\n\nQuestion:\n" + request.question());
    KnowledgeQaRecordEntity entity = new KnowledgeQaRecordEntity();
    entity.setUserId(userId);
    entity.setQuestion(request.question());
    entity.setAnswerMd(answer);
    entity.setModelName(aiGateway.modelName());
    knowledgeQaRecordMapper.insert(entity);
    return new KnowledgeAskResponse(answer, search.matches());
  }

  public KnowledgeSummaryResponse summarize(Long userId) {
    List<String> chunks = knowledgeChunkMapper.recentChunksByUser(userId, 20);
    if (chunks.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "Knowledge base is empty");
    String answer = aiGateway.complete(
        "You are a knowledge summarizer. Return concise Markdown sections.",
        "Summarize the following content:\n" + String.join("\n\n", chunks));
    return new KnowledgeSummaryResponse(answer);
  }

  private Long ensureDefaultFolder(Long userId) {
    KnowledgeFolderEntity folder = knowledgeFolderMapper.selectOne(new LambdaQueryWrapper<KnowledgeFolderEntity>()
        .eq(KnowledgeFolderEntity::getUserId, userId)
        .orderByAsc(KnowledgeFolderEntity::getId)
        .last("LIMIT 1"));
    if (folder != null) return folder.getId();
    KnowledgeFolderEntity entity = new KnowledgeFolderEntity();
    entity.setUserId(userId);
    entity.setName("默认知识库");
    knowledgeFolderMapper.insert(entity);
    return entity.getId();
  }

  private void ensureFolderOwned(Long userId, Long folderId) {
    long count = knowledgeFolderMapper.selectCount(new LambdaQueryWrapper<KnowledgeFolderEntity>()
        .eq(KnowledgeFolderEntity::getId, folderId)
        .eq(KnowledgeFolderEntity::getUserId, userId));
    if (count == 0) throw new ApiException(HttpStatus.NOT_FOUND, "Folder not found");
  }

  private FolderDTO folderById(Long folderId, Long userId) {
    List<Map<String, Object>> rows = knowledgeFolderMapper.oneWithFileCount(folderId, userId);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "Folder not found");
    Map<String, Object> map = rows.get(0);
    return new FolderDTO(
        DtoMapper.longValue(map.get("id")),
        DtoMapper.string(map.get("name")),
        DtoMapper.intValue(map.get("fileCount")),
        DtoMapper.string(map.get("createdAt")),
        DtoMapper.string(map.get("updatedAt")));
  }

  private KnowledgeFileDTO fileById(Long fileId, Long userId) {
    List<Map<String, Object>> rows = knowledgeFileMapper.oneWithFolderName(fileId, userId);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "File not found");
    Map<String, Object> map = rows.get(0);
    return new KnowledgeFileDTO(
        DtoMapper.longValue(map.get("id")),
        DtoMapper.longValue(map.get("folderId")),
        DtoMapper.string(map.get("folderName")),
        DtoMapper.string(map.get("name")),
        DtoMapper.string(map.get("fileType")),
        DtoMapper.string(map.get("storagePath")),
        DtoMapper.string(map.get("sourceType")),
        DtoMapper.string(map.get("sourceRef")),
        DtoMapper.string(map.get("status")),
        DtoMapper.string(map.get("createdAt")),
        DtoMapper.string(map.get("updatedAt")));
  }
}
