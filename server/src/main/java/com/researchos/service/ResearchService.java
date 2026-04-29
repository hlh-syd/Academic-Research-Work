package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.researchos.config.ResearchOsProperties;
import com.researchos.dto.ApiDtos.*;
import com.researchos.entity.*;
import com.researchos.mapper.*;
import com.researchos.support.ApiException;
import com.researchos.support.DtoMapper;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class ResearchService {
  private final ResearchSessionMapper researchSessionMapper;
  private final ResearchSearchMapper researchSearchMapper;
  private final PaperMapper paperMapper;
  private final ResearchSearchPaperMapper researchSearchPaperMapper;
  private final PaperSummaryMapper paperSummaryMapper;
  private final MindMapNodeMapper mindMapNodeMapper;
  private final KnowledgeFolderMapper knowledgeFolderMapper;
  private final KnowledgeFileMapper knowledgeFileMapper;
  private final KnowledgeChunkMapper knowledgeChunkMapper;
  private final ResearchOsProperties properties;
  private final AiGateway aiGateway;
  private final NotificationService notificationService;
  private final RestTemplate restTemplate = new RestTemplate();

  public ResearchService(
      ResearchSessionMapper researchSessionMapper,
      ResearchSearchMapper researchSearchMapper,
      PaperMapper paperMapper,
      ResearchSearchPaperMapper researchSearchPaperMapper,
      PaperSummaryMapper paperSummaryMapper,
      MindMapNodeMapper mindMapNodeMapper,
      KnowledgeFolderMapper knowledgeFolderMapper,
      KnowledgeFileMapper knowledgeFileMapper,
      KnowledgeChunkMapper knowledgeChunkMapper,
      ResearchOsProperties properties,
      AiGateway aiGateway,
      NotificationService notificationService) {
    this.researchSessionMapper = researchSessionMapper;
    this.researchSearchMapper = researchSearchMapper;
    this.paperMapper = paperMapper;
    this.researchSearchPaperMapper = researchSearchPaperMapper;
    this.paperSummaryMapper = paperSummaryMapper;
    this.mindMapNodeMapper = mindMapNodeMapper;
    this.knowledgeFolderMapper = knowledgeFolderMapper;
    this.knowledgeFileMapper = knowledgeFileMapper;
    this.knowledgeChunkMapper = knowledgeChunkMapper;
    this.properties = properties;
    this.aiGateway = aiGateway;
    this.notificationService = notificationService;
  }

  @Transactional
  public ResearchSearchResponse search(Long userId, ResearchSearchRequest request) {
    ResearchSessionEntity session = resolveSession(userId, request.sessionId());

    ResearchSearchEntity search = new ResearchSearchEntity();
    search.setUserId(userId);
    search.setSessionId(session.getId());
    search.setQueryText(request.queryText());
    search.setSource("academic");
    search.setResultCount(0);
    researchSearchMapper.insert(search);

    List<Map<String, Object>> rawPapers = loadAcademicPapers(request.queryText());
    List<PaperDTO> saved = new ArrayList<>();
    for (int i = 0; i < rawPapers.size(); i++) {
      long paperId = savePaper(rawPapers.get(i));
      try {
        ResearchSearchPaperEntity relation = new ResearchSearchPaperEntity();
        relation.setSearchId(search.getId());
        relation.setPaperId(paperId);
        relation.setRankNo(i + 1);
        researchSearchPaperMapper.insert(relation);
      } catch (DataIntegrityViolationException ignored) {
      }
      saved.add(paperById(paperId));
    }

    researchSearchMapper.update(
        null,
        new LambdaUpdateWrapper<ResearchSearchEntity>()
            .set(ResearchSearchEntity::getResultCount, saved.size())
            .eq(ResearchSearchEntity::getId, search.getId()));

    updateSessionAfterSearch(session.getId(), request.queryText());
    appendMindMap(userId, session.getId(), request.queryText(), saved);
    notificationService.create(
        userId,
        "research.search_completed",
        "Research search completed",
        "Found " + saved.size() + " papers for: " + request.queryText(),
        "research",
        String.valueOf(session.getId()),
        "{\"query\":\"" + jsonEscape(request.queryText()) + "\"}");
    return new ResearchSearchResponse(search.getId(), session.getId(), saved);
  }

  public ResearchDashboardResponse list(Long userId) {
    return dashboard(userId);
  }

  public ResearchDashboardResponse dashboard(Long userId) {
    ResearchSessionEntity session = ensureActiveSession(userId);
    List<ResearchSessionDTO> sessions = listSessions(userId);
    List<ResearchSearchEntity> searches = scopedSearches(userId, session, 8);
    List<PaperDTO> papers = scopedPapers(userId, session, 10);
    List<MindMapNodeDTO> nodes = scopedMindMapNodes(userId, session, 18);
    List<ResearchCardDTO> cards = buildCards(userId, session);
    return new ResearchDashboardResponse(
        DtoMapper.researchSession(session),
        sessions,
        cards,
        searches.stream().map(DtoMapper::researchSearch).toList(),
        papers,
        nodes
    );
  }

  public ResearchDetailsResponse details(Long userId, String type, Integer limit, Integer offset) {
    ResearchSessionEntity session = ensureActiveSession(userId);
    int safeLimit = limit == null ? 10 : Math.max(1, Math.min(limit, 50));
    int safeOffset = offset == null ? 0 : Math.max(offset, 0);
    List<ResearchPreviewDTO> all = detailItems(userId, session, type);
    int from = Math.min(safeOffset, all.size());
    int to = Math.min(from + safeLimit, all.size());
    return new ResearchDetailsResponse(type, (long) all.size(), all.subList(from, to));
  }

  public List<ResearchSessionDTO> sessions(Long userId) {
    ensureActiveSession(userId);
    return listSessions(userId);
  }

  @Transactional
  public ResearchSessionDTO createSession(Long userId, ResearchSessionCreateRequest request) {
    boolean activate = request.activate() == null || request.activate();
    ResearchSessionEntity entity = new ResearchSessionEntity();
    entity.setUserId(userId);
    entity.setTitle(defaultSessionTitle(request.title()));
    entity.setDateRangeDays(normalizeDateRange(request.dateRangeDays()));
    entity.setKeywordFilter(blankToNull(request.keywordFilter()));
    entity.setIsActive(activate ? 1 : 0);
    researchSessionMapper.insert(entity);
    if (activate) {
      activateSessionInternal(userId, entity.getId());
      entity = researchSessionMapper.selectById(entity.getId());
    }
    return DtoMapper.researchSession(entity);
  }

  @Transactional
  public ResearchSessionDTO updateSession(Long userId, Long sessionId, ResearchSessionCreateRequest request) {
    sessionOwned(userId, sessionId);
    researchSessionMapper.update(
        null,
        new LambdaUpdateWrapper<ResearchSessionEntity>()
            .set(request.title() != null && !request.title().isBlank(), ResearchSessionEntity::getTitle, request.title().trim())
            .set(request.dateRangeDays() != null, ResearchSessionEntity::getDateRangeDays, normalizeDateRange(request.dateRangeDays()))
            .set(request.keywordFilter() != null, ResearchSessionEntity::getKeywordFilter, blankToNull(request.keywordFilter()))
            .eq(ResearchSessionEntity::getId, sessionId)
            .eq(ResearchSessionEntity::getUserId, userId));
    if (request.activate() != null && request.activate()) {
      activateSessionInternal(userId, sessionId);
    }
    return DtoMapper.researchSession(sessionOwned(userId, sessionId));
  }

  @Transactional
  public ResearchSessionDTO activateSession(Long userId, Long sessionId) {
    sessionOwned(userId, sessionId);
    activateSessionInternal(userId, sessionId);
    return DtoMapper.researchSession(sessionOwned(userId, sessionId));
  }

  @Transactional
  public SummaryResponse summarize(Long userId, Long paperId) {
    ResearchSessionEntity session = ensureActiveSession(userId);
    PaperSummaryEntity existing = paperSummaryMapper.selectOne(new LambdaQueryWrapper<PaperSummaryEntity>()
        .eq(PaperSummaryEntity::getUserId, userId)
        .eq(PaperSummaryEntity::getSessionId, session.getId())
        .eq(PaperSummaryEntity::getPaperId, paperId)
        .orderByDesc(PaperSummaryEntity::getCreatedAt, PaperSummaryEntity::getId)
        .last("LIMIT 1"));
    if (existing != null) {
      return new SummaryResponse(paperId, existing.getSummaryMd());
    }

    PaperDTO paper = paperById(paperId);
    String summary = aiGateway.complete(
        "You are an academic paper summarizer. Output Markdown with problem, method, key findings, limitations, and reproducibility suggestions.",
        "Title: " + paper.title() + "\nSource: " + paper.source() + "\nAbstract: " + nullToEmpty(paper.abstractText()));
    PaperSummaryEntity entity = new PaperSummaryEntity();
    entity.setPaperId(paperId);
    entity.setUserId(userId);
    entity.setSessionId(session.getId());
    entity.setSummaryMd(summary);
    entity.setModelName(aiGateway.modelName());
    paperSummaryMapper.insert(entity);
    notificationService.create(
        userId,
        "research.summary_ready",
        "Paper summary generated",
        "Summary is ready for: " + paper.title(),
        "research",
        String.valueOf(paperId),
        "{\"paperId\":" + paperId + "}");
    return new SummaryResponse(paperId, summary);
  }

  @Transactional
  public AddToKnowledgeResponse addToKnowledge(Long userId, Long paperId) {
    PaperDTO paper = paperById(paperId);
    Long folderId = ensureDefaultFolder(userId);

    KnowledgeFileEntity existing = knowledgeFileMapper.selectOne(new LambdaQueryWrapper<KnowledgeFileEntity>()
        .eq(KnowledgeFileEntity::getUserId, userId)
        .eq(KnowledgeFileEntity::getSourceType, "paper")
        .eq(KnowledgeFileEntity::getSourceRef, String.valueOf(paperId))
        .last("LIMIT 1"));
    if (existing != null) {
      return new AddToKnowledgeResponse(existing.getId(), existing.getFolderId());
    }

    KnowledgeFileEntity file = new KnowledgeFileEntity();
    file.setUserId(userId);
    file.setFolderId(folderId);
    file.setName(safeTitle(paper.title()) + ".md");
    file.setFileType("MD");
    file.setSourceType("paper");
    file.setSourceRef(String.valueOf(paperId));
    file.setStatus("INDEXED");
    knowledgeFileMapper.insert(file);

    KnowledgeChunkEntity chunk = new KnowledgeChunkEntity();
    chunk.setFileId(file.getId());
    chunk.setChunkIndex(0);
    chunk.setContent("# " + paper.title() + "\n\n" + nullToEmpty(paper.abstractText()) + "\n\nSource: " + nullToEmpty(paper.url()));
    knowledgeChunkMapper.insert(chunk);

    notificationService.create(
        userId,
        "research.knowledge_added",
        "Paper added to knowledge",
        "Added to knowledge base: " + paper.title(),
        "knowledge",
        String.valueOf(file.getId()),
        "{\"paperId\":" + paperId + ",\"fileId\":" + file.getId() + "}");
    return new AddToKnowledgeResponse(file.getId(), folderId);
  }

  public MindMapResponse mindMap(Long userId) {
    ResearchSessionEntity session = ensureActiveSession(userId);
    return new MindMapResponse(session.getId(), scopedMindMapNodes(userId, session, 80));
  }

  private List<ResearchCardDTO> buildCards(Long userId, ResearchSessionEntity session) {
    List<ResearchPreviewDTO> paperItems = detailItems(userId, session, "papers");
    List<ResearchPreviewDTO> nodeItems = detailItems(userId, session, "mindmap");
    List<ResearchPreviewDTO> summaryItems = detailItems(userId, session, "summaries");
    List<ResearchPreviewDTO> knowledgeItems = detailItems(userId, session, "knowledge");
    List<ResearchPreviewDTO> historyItems = detailItems(userId, session, "history");
    return List.of(
        new ResearchCardDTO("papers", "论文结果", (long) paperItems.size(), trimPreview(paperItems, 5)),
        new ResearchCardDTO("mindmap", "思维导图节点", (long) nodeItems.size(), trimPreview(nodeItems, 5)),
        new ResearchCardDTO("summaries", "快速总结", (long) summaryItems.size(), trimPreview(summaryItems, 5)),
        new ResearchCardDTO("knowledge", "已加入知识库", (long) knowledgeItems.size(), trimPreview(knowledgeItems, 5)),
        new ResearchCardDTO("history", "历史搜索", (long) historyItems.size(), trimPreview(historyItems, 5))
    );
  }

  private List<ResearchPreviewDTO> trimPreview(List<ResearchPreviewDTO> items, int limit) {
    return items.size() <= limit ? items : items.subList(0, limit);
  }

  private List<ResearchPreviewDTO> detailItems(Long userId, ResearchSessionEntity session, String type) {
    return switch (type == null ? "" : type.toLowerCase()) {
      case "papers" -> scopedPapers(userId, session, 100).stream()
          .map(paper -> new ResearchPreviewDTO(
              paper.id(),
              paper.title(),
              firstNonBlank(paper.source(), paper.journal(), "Academic"),
              firstNonBlank(paper.status(), paper.publishYear() == null ? null : String.valueOf(paper.publishYear())),
              paper.createdAt()))
          .toList();
      case "mindmap" -> scopedMindMapNodes(userId, session, 100).stream()
          .map(node -> new ResearchPreviewDTO(node.id(), node.label(), node.nodeType(), node.weight() == null ? "" : node.weight().toPlainString(), node.createdAt()))
          .toList();
      case "summaries" -> scopedSummaries(userId, session).stream()
          .map(summary -> {
            PaperEntity paper = paperMapper.selectById(summary.getPaperId());
            String title = paper == null ? "Paper #" + summary.getPaperId() : paper.getTitle();
            String snippet = summary.getSummaryMd() == null ? "" : summary.getSummaryMd().replaceAll("\\s+", " ");
            if (snippet.length() > 120) snippet = snippet.substring(0, 120) + "...";
            return new ResearchPreviewDTO(summary.getId(), title, firstNonBlank(summary.getModelName(), "AI Summary"), snippet, DtoMapper.string(summary.getCreatedAt()));
          })
          .toList();
      case "knowledge" -> scopedKnowledgeFiles(userId, session).stream()
          .map(file -> new ResearchPreviewDTO(file.getId(), file.getName(), file.getStatus(), firstNonBlank(file.getSourceRef(), "paper"), DtoMapper.string(file.getCreatedAt())))
          .toList();
      case "history" -> scopedSearches(userId, session, 100).stream()
          .map(search -> new ResearchPreviewDTO(search.getId(), search.getQueryText(), search.getSource(), String.valueOf(search.getResultCount()), DtoMapper.string(search.getCreatedAt())))
          .toList();
      default -> List.of();
    };
  }

  private List<ResearchSearchEntity> scopedSearches(Long userId, ResearchSessionEntity session, int limit) {
    LambdaQueryWrapper<ResearchSearchEntity> wrapper = new LambdaQueryWrapper<ResearchSearchEntity>()
        .eq(ResearchSearchEntity::getUserId, userId)
        .eq(ResearchSearchEntity::getSessionId, session.getId())
        .orderByDesc(ResearchSearchEntity::getCreatedAt, ResearchSearchEntity::getId);
    LocalDateTime threshold = threshold(session);
    if (threshold != null) {
      wrapper.ge(ResearchSearchEntity::getCreatedAt, threshold);
    }
    if (session.getKeywordFilter() != null && !session.getKeywordFilter().isBlank()) {
      wrapper.like(ResearchSearchEntity::getQueryText, session.getKeywordFilter());
    }
    wrapper.last("LIMIT " + Math.max(limit, 1));
    return researchSearchMapper.selectList(wrapper);
  }

  private List<PaperDTO> scopedPapers(Long userId, ResearchSessionEntity session, int limit) {
    List<ResearchSearchEntity> searches = scopedSearches(userId, session, 200);
    if (searches.isEmpty()) return List.of();
    List<Long> searchIds = searches.stream().map(ResearchSearchEntity::getId).toList();
    List<ResearchSearchPaperEntity> relations = researchSearchPaperMapper.selectList(new LambdaQueryWrapper<ResearchSearchPaperEntity>()
        .in(ResearchSearchPaperEntity::getSearchId, searchIds)
        .orderByDesc(ResearchSearchPaperEntity::getCreatedAt, ResearchSearchPaperEntity::getId));
    if (relations.isEmpty()) return List.of();
    Set<Long> uniqueIds = new LinkedHashSet<>();
    for (ResearchSearchPaperEntity relation : relations) {
      uniqueIds.add(relation.getPaperId());
      if (uniqueIds.size() >= limit) break;
    }
    Map<Long, PaperEntity> paperMap = new LinkedHashMap<>();
    for (PaperEntity paper : paperMapper.selectBatchIds(uniqueIds)) {
      paperMap.put(paper.getId(), paper);
    }
    List<PaperDTO> out = new ArrayList<>();
    for (Long paperId : uniqueIds) {
      PaperEntity paper = paperMap.get(paperId);
      if (paper != null) {
        out.add(DtoMapper.paper(paper));
      }
    }
    return out;
  }

  private List<PaperSummaryEntity> scopedSummaries(Long userId, ResearchSessionEntity session) {
    List<PaperSummaryEntity> summaries = paperSummaryMapper.selectList(new LambdaQueryWrapper<PaperSummaryEntity>()
        .eq(PaperSummaryEntity::getUserId, userId)
        .eq(PaperSummaryEntity::getSessionId, session.getId())
        .orderByDesc(PaperSummaryEntity::getCreatedAt, PaperSummaryEntity::getId));
    LocalDateTime threshold = threshold(session);
    String keyword = blankToNull(session.getKeywordFilter());
    if (threshold == null && keyword == null) return summaries;

    List<PaperSummaryEntity> filtered = new ArrayList<>();
    for (PaperSummaryEntity summary : summaries) {
      if (threshold != null && summary.getCreatedAt() != null && summary.getCreatedAt().isBefore(threshold)) {
        continue;
      }
      if (keyword != null) {
        PaperEntity paper = paperMapper.selectById(summary.getPaperId());
        String haystack = (paper == null ? "" : paper.getTitle()) + " " + nullToEmpty(summary.getSummaryMd());
        if (!haystack.toLowerCase().contains(keyword.toLowerCase())) {
          continue;
        }
      }
      filtered.add(summary);
    }
    return filtered;
  }

  private List<MindMapNodeDTO> scopedMindMapNodes(Long userId, ResearchSessionEntity session, int limit) {
    LambdaQueryWrapper<MindMapNodeEntity> wrapper = new LambdaQueryWrapper<MindMapNodeEntity>()
        .eq(MindMapNodeEntity::getUserId, userId)
        .eq(MindMapNodeEntity::getSessionId, session.getId())
        .orderByDesc(MindMapNodeEntity::getWeight, MindMapNodeEntity::getCreatedAt, MindMapNodeEntity::getId)
        .last("LIMIT " + Math.max(limit, 1));
    String keyword = blankToNull(session.getKeywordFilter());
    if (keyword != null) {
      wrapper.like(MindMapNodeEntity::getLabel, keyword);
    }
    return mindMapNodeMapper.selectList(wrapper).stream()
        .map(DtoMapper::mindMapNode)
        .toList();
  }

  private List<KnowledgeFileEntity> scopedKnowledgeFiles(Long userId, ResearchSessionEntity session) {
    List<PaperDTO> papers = scopedPapers(userId, session, 500);
    if (papers.isEmpty()) return List.of();
    Set<String> refs = new LinkedHashSet<>();
    for (PaperDTO paper : papers) {
      refs.add(String.valueOf(paper.id()));
    }
    List<KnowledgeFileEntity> files = knowledgeFileMapper.selectList(new LambdaQueryWrapper<KnowledgeFileEntity>()
        .eq(KnowledgeFileEntity::getUserId, userId)
        .eq(KnowledgeFileEntity::getSourceType, "paper")
        .in(KnowledgeFileEntity::getSourceRef, refs)
        .orderByDesc(KnowledgeFileEntity::getCreatedAt, KnowledgeFileEntity::getId));
    LocalDateTime threshold = threshold(session);
    if (threshold == null) return files;
    return files.stream()
        .filter(file -> file.getCreatedAt() == null || !file.getCreatedAt().isBefore(threshold))
        .toList();
  }

  private List<ResearchSessionDTO> listSessions(Long userId) {
    return researchSessionMapper.selectList(new LambdaQueryWrapper<ResearchSessionEntity>()
            .eq(ResearchSessionEntity::getUserId, userId)
            .orderByDesc(ResearchSessionEntity::getIsActive, ResearchSessionEntity::getUpdatedAt, ResearchSessionEntity::getId))
        .stream()
        .map(DtoMapper::researchSession)
        .toList();
  }

  private ResearchSessionEntity resolveSession(Long userId, Long sessionId) {
    return sessionId == null ? ensureActiveSession(userId) : sessionOwned(userId, sessionId);
  }

  private ResearchSessionEntity ensureActiveSession(Long userId) {
    ResearchSessionEntity session = researchSessionMapper.selectOne(new LambdaQueryWrapper<ResearchSessionEntity>()
        .eq(ResearchSessionEntity::getUserId, userId)
        .eq(ResearchSessionEntity::getIsActive, 1)
        .orderByDesc(ResearchSessionEntity::getUpdatedAt, ResearchSessionEntity::getId)
        .last("LIMIT 1"));
    if (session != null) return session;

    ResearchSessionEntity first = researchSessionMapper.selectOne(new LambdaQueryWrapper<ResearchSessionEntity>()
        .eq(ResearchSessionEntity::getUserId, userId)
        .orderByAsc(ResearchSessionEntity::getId)
        .last("LIMIT 1"));
    if (first != null) {
      activateSessionInternal(userId, first.getId());
      return sessionOwned(userId, first.getId());
    }

    ResearchSessionEntity entity = new ResearchSessionEntity();
    entity.setUserId(userId);
    entity.setTitle("Default Research Session");
    entity.setIsActive(1);
    researchSessionMapper.insert(entity);
    return entity;
  }

  private ResearchSessionEntity sessionOwned(Long userId, Long sessionId) {
    ResearchSessionEntity session = researchSessionMapper.selectOne(new LambdaQueryWrapper<ResearchSessionEntity>()
        .eq(ResearchSessionEntity::getId, sessionId)
        .eq(ResearchSessionEntity::getUserId, userId)
        .last("LIMIT 1"));
    if (session == null) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Research session not found");
    }
    return session;
  }

  private void activateSessionInternal(Long userId, Long sessionId) {
    researchSessionMapper.update(
        null,
        new LambdaUpdateWrapper<ResearchSessionEntity>()
            .setSql("is_active = CASE WHEN id = " + sessionId + " THEN 1 ELSE 0 END")
            .eq(ResearchSessionEntity::getUserId, userId));
  }

  private void updateSessionAfterSearch(Long sessionId, String queryText) {
    LambdaUpdateWrapper<ResearchSessionEntity> update = new LambdaUpdateWrapper<ResearchSessionEntity>()
        .set(ResearchSessionEntity::getLastSearchAt, LocalDateTime.now())
        .setSql("updated_at = CURRENT_TIMESTAMP")
        .eq(ResearchSessionEntity::getId, sessionId);
    if (queryText != null && !queryText.isBlank()) {
      update.setSql("title = CASE WHEN title IS NULL OR title = '' OR title = 'New Research Session' THEN '" + sqlEscape(defaultSessionTitle(queryText)) + "' ELSE title END");
    }
    researchSessionMapper.update(null, update);
  }

  private void appendMindMap(Long userId, Long sessionId, String queryText, List<PaperDTO> papers) {
    MindMapNodeEntity root = new MindMapNodeEntity();
    root.setUserId(userId);
    root.setSessionId(sessionId);
    root.setLabel(abbreviate(queryText, 120));
    root.setNodeType("query");
    root.setWeight(BigDecimal.valueOf(1.0));
    root.setSortNo(0);
    root.setSummarySnippet("Search topic");
    mindMapNodeMapper.insert(root);

    for (int i = 0; i < Math.min(papers.size(), 5); i++) {
      PaperDTO paper = papers.get(i);
      MindMapNodeEntity child = new MindMapNodeEntity();
      child.setUserId(userId);
      child.setSessionId(sessionId);
      child.setLabel(abbreviate(paper.title(), 96));
      child.setNodeType("paper");
      child.setParentId(root.getId());
      child.setSourcePaperId(paper.id());
      child.setSortNo(i + 1);
      child.setSummarySnippet(abbreviate(firstNonBlank(paper.journal(), paper.source(), paper.abstractText()), 220));
      child.setWeight(BigDecimal.valueOf(Math.max(0.3d, 0.95d - (i * 0.1d))));
      mindMapNodeMapper.insert(child);
    }
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> loadAcademicPapers(String query) {
    if (properties.search().academicProviderUrl() != null && !properties.search().academicProviderUrl().isBlank()) {
      Map<String, Object> provider = restTemplate.postForObject(properties.search().academicProviderUrl(), Map.of("query", query), Map.class);
      return provider == null ? List.of() : (List<Map<String, Object>>) provider.getOrDefault("papers", List.of());
    }
    String url = UriComponentsBuilder.fromHttpUrl("https://api.crossref.org/works")
        .queryParam("query", query)
        .queryParam("rows", 10)
        .build()
        .encode()
        .toUriString();
    Map<String, Object> response = restTemplate.getForObject(url, Map.class);
    Map<String, Object> message = response == null ? Map.of() : (Map<String, Object>) response.getOrDefault("message", Map.of());
    List<Map<String, Object>> items = (List<Map<String, Object>>) message.getOrDefault("items", List.of());
    return items.stream().map(this::crossrefToPaper).toList();
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> crossrefToPaper(Map<String, Object> item) {
    String title = firstString((List<?>) item.get("title"), "Untitled paper");
    String journal = firstString((List<?>) item.get("container-title"), "Crossref");
    String doi = string(item.get("DOI"));
    String url = string(item.getOrDefault("URL", doi == null ? null : "https://doi.org/" + doi));
    String authors = "";
    if (item.get("author") instanceof List<?> authorList) {
      authors = authorList.stream().limit(8).map(author -> {
        Map<String, Object> row = (Map<String, Object>) author;
        return (string(row.getOrDefault("given", "")) + " " + string(row.getOrDefault("family", ""))).trim();
      }).filter(s -> !s.isBlank()).reduce((a, b) -> a + ", " + b).orElse("");
    }
    Integer year = null;
    if (item.get("published-print") instanceof Map<?, ?> published && published.get("date-parts") instanceof List<?> parts && !parts.isEmpty()) {
      Object first = parts.get(0);
      if (first instanceof List<?> date && !date.isEmpty() && date.get(0) instanceof Number n) year = n.intValue();
    }
    return Map.of(
        "title", title,
        "authors", authors,
        "source", "Crossref",
        "journal", journal,
        "publishYear", year == null ? "" : year,
        "doi", doi == null ? "" : doi,
        "url", url == null ? "" : url,
        "abstractText", string(item.getOrDefault("abstract", ""))
    );
  }

  private long savePaper(Map<String, Object> paper) {
    PaperEntity entity = new PaperEntity();
    entity.setTitle(value(paper, "title"));
    entity.setAuthors(value(paper, "authors"));
    entity.setSource(value(paper, "source"));
    entity.setJournal(value(paper, "journal"));
    entity.setPublishYear(intOrNull(paper.get("publishYear")));
    entity.setDoi(value(paper, "doi"));
    entity.setUrl(value(paper, "url"));
    entity.setAbstractText(value(paper, "abstractText"));
    entity.setStatus("PENDING");
    paperMapper.insert(entity);
    return entity.getId();
  }

  private PaperDTO paperById(Long paperId) {
    PaperEntity row = paperMapper.selectById(paperId);
    if (row == null) throw new ApiException(HttpStatus.NOT_FOUND, "Paper not found");
    return DtoMapper.paper(row);
  }

  private Long ensureDefaultFolder(Long userId) {
    KnowledgeFolderEntity folder = knowledgeFolderMapper.selectOne(new LambdaQueryWrapper<KnowledgeFolderEntity>()
        .eq(KnowledgeFolderEntity::getUserId, userId)
        .orderByAsc(KnowledgeFolderEntity::getId)
        .last("LIMIT 1"));
    if (folder != null) return folder.getId();
    KnowledgeFolderEntity entity = new KnowledgeFolderEntity();
    entity.setUserId(userId);
    entity.setName("Default Knowledge Base");
    knowledgeFolderMapper.insert(entity);
    return entity.getId();
  }

  private LocalDateTime threshold(ResearchSessionEntity session) {
    if (session.getDateRangeDays() == null || session.getDateRangeDays() <= 0) return null;
    return LocalDateTime.now().minusDays(session.getDateRangeDays());
  }

  private Integer normalizeDateRange(Integer value) {
    if (value == null || value <= 0) return null;
    return Math.min(value, 365);
  }

  private String defaultSessionTitle(String value) {
    String text = blankToNull(value);
    return text == null ? "New Research Session" : abbreviate(text, 96);
  }

  private String abbreviate(String value, int max) {
    String safe = nullToEmpty(value).trim();
    if (safe.length() <= max) return safe;
    return safe.substring(0, Math.max(0, max - 3)) + "...";
  }

  private String firstString(List<?> values, String fallback) {
    if (values == null || values.isEmpty() || values.get(0) == null) return fallback;
    return String.valueOf(values.get(0));
  }

  private String value(Map<String, Object> body, String key) {
    return body.get(key) == null ? null : String.valueOf(body.get(key));
  }

  private String string(Object value) {
    return value == null ? null : String.valueOf(value);
  }

  private String nullToEmpty(String value) {
    return value == null ? "" : value;
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }

  private Integer intOrNull(Object value) {
    if (value == null || String.valueOf(value).isBlank()) return null;
    if (value instanceof Number n) return n.intValue();
    return Integer.parseInt(String.valueOf(value));
  }

  private String safeTitle(String value) {
    return value.replaceAll("[\\\\/:*?\"<>|]", "_");
  }

  private String firstNonBlank(String... values) {
    for (String value : values) {
      if (value != null && !value.isBlank()) return value;
    }
    return "";
  }

  private String jsonEscape(String value) {
    return nullToEmpty(value).replace("\\", "\\\\").replace("\"", "\\\"");
  }

  private String sqlEscape(String value) {
    return nullToEmpty(value).replace("'", "''");
  }
}
