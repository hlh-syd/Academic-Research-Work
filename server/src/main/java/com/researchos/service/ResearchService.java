package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.researchos.config.ResearchOsProperties;
import com.researchos.dto.ApiDtos.*;
import com.researchos.entity.*;
import com.researchos.mapper.*;
import com.researchos.support.ApiException;
import com.researchos.support.DtoMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class ResearchService {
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
  private final RestTemplate restTemplate = new RestTemplate();

  public ResearchService(
      ResearchSearchMapper researchSearchMapper,
      PaperMapper paperMapper,
      ResearchSearchPaperMapper researchSearchPaperMapper,
      PaperSummaryMapper paperSummaryMapper,
      MindMapNodeMapper mindMapNodeMapper,
      KnowledgeFolderMapper knowledgeFolderMapper,
      KnowledgeFileMapper knowledgeFileMapper,
      KnowledgeChunkMapper knowledgeChunkMapper,
      ResearchOsProperties properties,
      AiGateway aiGateway) {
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
  }

  @Transactional
  public ResearchSearchResponse search(Long userId, ResearchSearchRequest request) {
    ResearchSearchEntity search = new ResearchSearchEntity();
    search.setUserId(userId);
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

    return new ResearchSearchResponse(search.getId(), saved);
  }

  public ResearchDashboardResponse list(Long userId) {
    List<ResearchSearchHistoryDTO> searches = researchSearchMapper.selectList(new LambdaQueryWrapper<ResearchSearchEntity>()
            .eq(ResearchSearchEntity::getUserId, userId)
            .orderByDesc(ResearchSearchEntity::getCreatedAt)
            .last("LIMIT 20"))
        .stream()
        .map(DtoMapper::researchSearch)
        .toList();

    List<PaperDTO> papers = paperMapper.selectList(new LambdaQueryWrapper<PaperEntity>()
            .orderByDesc(PaperEntity::getCreatedAt)
            .last("LIMIT 50"))
        .stream()
        .map(DtoMapper::paper)
        .toList();

    return new ResearchDashboardResponse(searches, papers);
  }

  @Transactional
  public SummaryResponse summarize(Long userId, Long paperId) {
    PaperDTO paper = paperById(paperId);
    String summary = aiGateway.complete(
        "You are an academic paper summarizer. Output Markdown with problem, method, key findings, limitations, and reproducibility suggestions.",
        "Title: " + paper.title() + "\nSource: " + paper.source() + "\nAbstract: " + nullToEmpty(paper.abstractText()));
    PaperSummaryEntity entity = new PaperSummaryEntity();
    entity.setPaperId(paperId);
    entity.setUserId(userId);
    entity.setSummaryMd(summary);
    entity.setModelName(aiGateway.modelName());
    paperSummaryMapper.insert(entity);
    return new SummaryResponse(paperId, summary);
  }

  @Transactional
  public AddToKnowledgeResponse addToKnowledge(Long userId, Long paperId) {
    PaperDTO paper = paperById(paperId);
    Long folderId = ensureDefaultFolder(userId);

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
    return new AddToKnowledgeResponse(file.getId(), folderId);
  }

  public MindMapResponse mindMap(Long userId) {
    List<MindMapNodeDTO> nodes = mindMapNodeMapper.selectList(new LambdaQueryWrapper<MindMapNodeEntity>()
            .eq(MindMapNodeEntity::getUserId, userId)
            .orderByDesc(MindMapNodeEntity::getWeight, MindMapNodeEntity::getId)
            .last("LIMIT 80"))
        .stream()
        .map(DtoMapper::mindMapNode)
        .toList();
    return new MindMapResponse(nodes);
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
    entity.setName("默认知识库");
    knowledgeFolderMapper.insert(entity);
    return entity.getId();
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

  private Integer intOrNull(Object value) {
    if (value == null || String.valueOf(value).isBlank()) return null;
    if (value instanceof Number n) return n.intValue();
    return Integer.parseInt(String.valueOf(value));
  }

  private String safeTitle(String value) {
    return value.replaceAll("[\\\\/:*?\"<>|]", "_");
  }
}
