package com.researchos.controller;

import com.researchos.dto.ApiDtos.*;
import com.researchos.service.KnowledgeService;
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
@RequestMapping("/api/v1/knowledge")
@Tag(name = "Knowledge", description = "Knowledge folders, files, search, summary, and question answering")
public class KnowledgeController {
  private final KnowledgeService knowledgeService;

  public KnowledgeController(KnowledgeService knowledgeService) {
    this.knowledgeService = knowledgeService;
  }

  @GetMapping("/folders")
  @Operation(summary = "List knowledge folders")
  public ApiResponse<List<FolderDTO>> folders(@RequestAttribute Long userId) {
    return ApiResponse.ok(knowledgeService.folders(userId));
  }

  @PostMapping("/folders")
  @Operation(summary = "Create knowledge folder")
  public ApiResponse<FolderDTO> createFolder(@RequestAttribute Long userId, @Valid @RequestBody FolderRequest body) {
    return ApiResponse.ok(knowledgeService.createFolder(userId, body));
  }

  @PutMapping("/folders/{folderId}")
  @Operation(summary = "Rename knowledge folder")
  public ApiResponse<FolderDTO> renameFolder(@RequestAttribute Long userId, @PathVariable Long folderId, @Valid @RequestBody FolderRequest body) {
    return ApiResponse.ok(knowledgeService.renameFolder(userId, folderId, body));
  }

  @DeleteMapping("/folders/{folderId}")
  @Operation(summary = "Delete empty knowledge folder")
  public ApiResponse<DeleteResponse> deleteFolder(@RequestAttribute Long userId, @PathVariable Long folderId) {
    return ApiResponse.ok(knowledgeService.deleteFolder(userId, folderId));
  }

  @GetMapping("/files")
  @Operation(summary = "List knowledge files")
  public ApiResponse<List<KnowledgeFileDTO>> files(@RequestAttribute Long userId) {
    return ApiResponse.ok(knowledgeService.files(userId));
  }

  @PostMapping("/files")
  @Operation(summary = "Create or register a knowledge file")
  public ApiResponse<KnowledgeFileDTO> createFile(@RequestAttribute Long userId, @Valid @RequestBody KnowledgeFileRequest body) {
    return ApiResponse.ok(knowledgeService.createFile(userId, body));
  }

  @DeleteMapping("/files/{fileId}")
  @Operation(summary = "Delete knowledge file")
  public ApiResponse<DeleteResponse> deleteFile(@RequestAttribute Long userId, @PathVariable Long fileId) {
    return ApiResponse.ok(knowledgeService.deleteFile(userId, fileId));
  }

  @PostMapping("/files/batch-delete")
  @Operation(summary = "Batch delete knowledge files")
  public ApiResponse<BatchDeleteResponse> batchDelete(@RequestAttribute Long userId, @Valid @RequestBody BatchDeleteRequest body) {
    return ApiResponse.ok(knowledgeService.batchDelete(userId, body));
  }

  @PostMapping("/search")
  @Operation(summary = "Search knowledge base")
  public ApiResponse<KnowledgeSearchResponse> search(@RequestAttribute Long userId, @Valid @RequestBody KnowledgeSearchRequest body) {
    return ApiResponse.ok(knowledgeService.search(userId, body));
  }

  @PostMapping("/summary")
  @Operation(summary = "Summarize current knowledge base")
  public ApiResponse<KnowledgeSummaryResponse> summarize(@RequestAttribute Long userId) {
    return ApiResponse.ok(knowledgeService.summarize(userId));
  }

  @PostMapping("/ask")
  @Operation(summary = "Ask based on knowledge base")
  public ApiResponse<KnowledgeAskResponse> ask(@RequestAttribute Long userId, @Valid @RequestBody KnowledgeAskRequest body) {
    return ApiResponse.ok(knowledgeService.ask(userId, body));
  }
}
