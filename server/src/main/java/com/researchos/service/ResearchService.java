package com.researchos.service;

import com.researchos.config.ResearchOsProperties;
import com.researchos.dto.ApiDtos.*;
import com.researchos.support.ApiException;
import com.researchos.support.Db;
import com.researchos.support.DtoMapper;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

@Service
public class ResearchService {
  private final JdbcTemplate jdbc;
  private final ResearchOsProperties properties;
  private final AiGateway aiGateway;
  private final RestTemplate restTemplate = new RestTemplate();

  public ResearchService(JdbcTemplate jdbc, ResearchOsProperties properties, AiGateway aiGateway) {
    this.jdbc = jdbc;
    this.properties = properties;
    this.aiGateway = aiGateway;
  }

  @Transactional
  public ResearchSearchResponse search(Long userId, ResearchSearchRequest request) {
    Long searchId = createSearch(userId, request.queryText());
    List<Map<String, Object>> rawPapers = loadAcademicPapers(request.queryText());
    List<PaperDTO> saved = new ArrayList<>();
    for (int i = 0; i < rawPapers.size(); i++) {
      long paperId = savePaper(rawPapers.get(i));
      jdbc.update("INSERT IGNORE INTO research_search_papers (search_id, paper_id, rank_no) VALUES (?, ?, ?)", searchId, paperId, i + 1);
      saved.add(paperById(paperId));
    }
    jdbc.update("UPDATE research_searches SET result_count = ? WHERE id = ?", saved.size(), searchId);
    return new ResearchSearchResponse(searchId, saved);
  }

  public ResearchDashboardResponse list(Long userId) {
    List<ResearchSearchHistoryDTO> searches = jdbc.query("SELECT * FROM research_searches WHERE user_id = ? ORDER BY created_at DESC LIMIT 20",
        (rs, rowNum) -> DtoMapper.researchSearch(Db.row(rs)), userId);
    List<PaperDTO> papers = jdbc.query("SELECT * FROM papers ORDER BY created_at DESC LIMIT 50", (rs, rowNum) -> DtoMapper.paper(Db.row(rs)));
    return new ResearchDashboardResponse(searches, papers);
  }

  @Transactional
  public SummaryResponse summarize(Long userId, Long paperId) {
    PaperDTO paper = paperById(paperId);
    String summary = aiGateway.complete("你是严谨的学术论文总结助手，输出 Markdown，包含研究问题、方法、关键发现、局限性和可复现实验建议。",
        "标题：" + paper.title() + "\n来源：" + paper.source() + "\n摘要：" + nullToEmpty(paper.abstractText()));
    jdbc.update("INSERT INTO paper_summaries (paper_id, user_id, summary_md, model_name) VALUES (?, ?, ?, ?)",
        paperId, userId, summary, aiGateway.modelName());
    return new SummaryResponse(paperId, summary);
  }

  @Transactional
  public AddToKnowledgeResponse addToKnowledge(Long userId, Long paperId) {
    PaperDTO paper = paperById(paperId);
    Long folderId = ensureDefaultFolder(userId);
    jdbc.update("""
        INSERT INTO knowledge_files (user_id, folder_id, name, file_type, source_type, source_ref, status)
        VALUES (?, ?, ?, ?, ?, ?, ?)
        """, userId, folderId, safeTitle(paper.title()) + ".md", "MD", "paper", String.valueOf(paperId), "INDEXED");
    Long fileId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
    String content = "# " + paper.title() + "\n\n" + nullToEmpty(paper.abstractText()) + "\n\nSource: " + nullToEmpty(paper.url());
    jdbc.update("INSERT INTO knowledge_chunks (file_id, chunk_index, content) VALUES (?, ?, ?)", fileId, 0, content);
    return new AddToKnowledgeResponse(fileId, folderId);
  }

  public MindMapResponse mindMap(Long userId) {
    List<MindMapNodeDTO> nodes = jdbc.query("SELECT * FROM mind_map_nodes WHERE user_id = ? ORDER BY weight DESC, id DESC LIMIT 80",
        (rs, rowNum) -> DtoMapper.mindMapNode(Db.row(rs)), userId);
    return new MindMapResponse(nodes);
  }

  private Long createSearch(Long userId, String query) {
    KeyHolder keyHolder = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement(
          "INSERT INTO research_searches (user_id, query_text, source) VALUES (?, ?, ?)",
          Statement.RETURN_GENERATED_KEYS);
      ps.setLong(1, userId);
      ps.setString(2, query);
      ps.setString(3, "academic");
      return ps;
    }, keyHolder);
    return keyHolder.getKey().longValue();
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
    KeyHolder keyHolder = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement("""
          INSERT INTO papers (title, authors, source, journal, publish_year, doi, url, abstract_text, status)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
          """, Statement.RETURN_GENERATED_KEYS);
      ps.setString(1, value(paper, "title"));
      ps.setString(2, value(paper, "authors"));
      ps.setString(3, value(paper, "source"));
      ps.setString(4, value(paper, "journal"));
      ps.setObject(5, intOrNull(paper.get("publishYear")));
      ps.setString(6, value(paper, "doi"));
      ps.setString(7, value(paper, "url"));
      ps.setString(8, value(paper, "abstractText"));
      ps.setString(9, "PENDING");
      return ps;
    }, keyHolder);
    return keyHolder.getKey().longValue();
  }

  private PaperDTO paperById(Long paperId) {
    List<PaperDTO> rows = jdbc.query("SELECT * FROM papers WHERE id = ?", (rs, rowNum) -> DtoMapper.paper(Db.row(rs)), paperId);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "论文不存在");
    return rows.get(0);
  }

  private Long ensureDefaultFolder(Long userId) {
    List<Long> ids = jdbc.query("SELECT id FROM knowledge_folders WHERE user_id = ? ORDER BY id LIMIT 1", (rs, rowNum) -> rs.getLong(1), userId);
    if (!ids.isEmpty()) return ids.get(0);
    jdbc.update("INSERT INTO knowledge_folders (user_id, name) VALUES (?, ?)", userId, "默认知识库");
    return jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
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
