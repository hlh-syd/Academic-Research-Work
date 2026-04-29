package com.researchos.config;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import javax.sql.DataSource;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SchemaBootstrap implements ApplicationRunner {
  private final JdbcTemplate jdbcTemplate;
  private final DataSource dataSource;

  public SchemaBootstrap(JdbcTemplate jdbcTemplate, DataSource dataSource) {
    this.jdbcTemplate = jdbcTemplate;
    this.dataSource = dataSource;
  }

  @Override
  public void run(ApplicationArguments args) throws Exception {
    createTables();
    ensureColumns();
    ensureIndexes();
    migrateResearchSessions();
    ensureUserPreferenceRows();
  }

  private void createTables() {
    jdbcTemplate.execute("""
        CREATE TABLE IF NOT EXISTS research_sessions (
          id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
          user_id BIGINT NOT NULL,
          title VARCHAR(255) NOT NULL,
          date_range_days INT NULL,
          keyword_filter VARCHAR(255) NULL,
          is_active TINYINT NOT NULL DEFAULT 1,
          last_search_at DATETIME NULL,
          created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
          updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
        )
        """);
    jdbcTemplate.execute("""
        CREATE TABLE IF NOT EXISTS user_notifications (
          id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
          user_id BIGINT NOT NULL,
          type VARCHAR(64) NOT NULL,
          title VARCHAR(255) NOT NULL,
          content TEXT NULL,
          read_at DATETIME NULL,
          route VARCHAR(64) NULL,
          payload_ref VARCHAR(128) NULL,
          payload_json TEXT NULL,
          created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
        )
        """);
    jdbcTemplate.execute("""
        CREATE TABLE IF NOT EXISTS user_preferences (
          user_id BIGINT NOT NULL PRIMARY KEY,
          theme VARCHAR(16) NOT NULL DEFAULT 'light',
          notifications_enabled TINYINT NOT NULL DEFAULT 1,
          timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai',
          created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
          updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
        )
        """);
  }

  private void ensureColumns() throws SQLException {
    ensureColumn("research_searches", "session_id", "ALTER TABLE research_searches ADD COLUMN session_id BIGINT NULL AFTER user_id");
    ensureColumn("mind_map_nodes", "session_id", "ALTER TABLE mind_map_nodes ADD COLUMN session_id BIGINT NULL AFTER user_id");
    ensureColumn("mind_map_nodes", "source_paper_id", "ALTER TABLE mind_map_nodes ADD COLUMN source_paper_id BIGINT NULL AFTER parent_id");
    ensureColumn("mind_map_nodes", "sort_no", "ALTER TABLE mind_map_nodes ADD COLUMN sort_no INT NULL AFTER source_paper_id");
    ensureColumn("mind_map_nodes", "summary_snippet", "ALTER TABLE mind_map_nodes ADD COLUMN summary_snippet TEXT NULL AFTER sort_no");
    ensureColumn("paper_summaries", "session_id", "ALTER TABLE paper_summaries ADD COLUMN session_id BIGINT NULL AFTER user_id");
  }

  private void ensureIndexes() throws SQLException {
    ensureIndex("research_searches", "idx_research_searches_user_session_created", "CREATE INDEX idx_research_searches_user_session_created ON research_searches (user_id, session_id, created_at)");
    ensureIndex("paper_summaries", "idx_paper_summaries_user_session_created", "CREATE INDEX idx_paper_summaries_user_session_created ON paper_summaries (user_id, session_id, created_at)");
    ensureIndex("mind_map_nodes", "idx_mind_map_nodes_user_session", "CREATE INDEX idx_mind_map_nodes_user_session ON mind_map_nodes (user_id, session_id)");
    ensureIndex("user_notifications", "idx_user_notifications_user_read_created", "CREATE INDEX idx_user_notifications_user_read_created ON user_notifications (user_id, read_at, created_at)");
    ensureIndex("research_sessions", "idx_research_sessions_user_active_updated", "CREATE INDEX idx_research_sessions_user_active_updated ON research_sessions (user_id, is_active, updated_at)");
  }

  private void ensureUserPreferenceRows() {
    jdbcTemplate.update("""
        INSERT INTO user_preferences (user_id, theme, notifications_enabled, timezone)
        SELECT u.id, 'light', 1, 'Asia/Shanghai'
        FROM users u
        LEFT JOIN user_preferences up ON up.user_id = u.id
        WHERE up.user_id IS NULL
        """);
  }

  private void migrateResearchSessions() {
    List<Long> userIds = jdbcTemplate.queryForList("SELECT id FROM users", Long.class);
    for (Long userId : userIds) {
      Long activeSessionId = jdbcTemplate.query(
          "SELECT id FROM research_sessions WHERE user_id = ? AND is_active = 1 ORDER BY updated_at DESC, id DESC LIMIT 1",
          rs -> rs.next() ? rs.getLong(1) : null,
          userId);

      if (activeSessionId == null) {
        Long latestSearchId = jdbcTemplate.query(
            "SELECT id FROM research_searches WHERE user_id = ? ORDER BY created_at DESC, id DESC LIMIT 1",
            rs -> rs.next() ? rs.getLong(1) : null,
            userId);
        String title = latestSearchId == null ? "Default Research Session" : "Imported Research Session";
        jdbcTemplate.update(
            "INSERT INTO research_sessions (user_id, title, is_active, date_range_days, keyword_filter) VALUES (?, ?, 1, NULL, NULL)",
            userId,
            title);
        activeSessionId = jdbcTemplate.query(
            "SELECT id FROM research_sessions WHERE user_id = ? ORDER BY id DESC LIMIT 1",
            rs -> rs.next() ? rs.getLong(1) : null,
            userId);
      }

      jdbcTemplate.update("UPDATE research_sessions SET is_active = CASE WHEN id = ? THEN 1 ELSE 0 END WHERE user_id = ?", activeSessionId, userId);
      jdbcTemplate.update("UPDATE research_searches SET session_id = ? WHERE user_id = ? AND session_id IS NULL", activeSessionId, userId);
      jdbcTemplate.update("UPDATE paper_summaries SET session_id = ? WHERE user_id = ? AND session_id IS NULL", activeSessionId, userId);
      jdbcTemplate.update("UPDATE mind_map_nodes SET session_id = ? WHERE user_id = ? AND session_id IS NULL", activeSessionId, userId);
      jdbcTemplate.update("""
          UPDATE research_sessions
          SET last_search_at = (
            SELECT MAX(created_at) FROM research_searches rs
            WHERE rs.user_id = ? AND rs.session_id = research_sessions.id
          )
          WHERE user_id = ?
          """, userId, userId);
    }
  }

  private void ensureColumn(String tableName, String columnName, String ddl) throws SQLException {
    if (!hasColumn(tableName, columnName)) {
      jdbcTemplate.execute(ddl);
    }
  }

  private void ensureIndex(String tableName, String indexName, String ddl) throws SQLException {
    if (!hasIndex(tableName, indexName)) {
      jdbcTemplate.execute(ddl);
    }
  }

  private boolean hasColumn(String tableName, String columnName) throws SQLException {
    try (Connection connection = dataSource.getConnection()) {
      DatabaseMetaData metaData = connection.getMetaData();
      String catalog = connection.getCatalog();
      try (ResultSet columns = metaData.getColumns(catalog, null, tableName, columnName)) {
        return columns.next();
      }
    }
  }

  private boolean hasIndex(String tableName, String indexName) throws SQLException {
    try (Connection connection = dataSource.getConnection()) {
      DatabaseMetaData metaData = connection.getMetaData();
      String catalog = connection.getCatalog();
      try (ResultSet indexes = metaData.getIndexInfo(catalog, null, tableName, false, false)) {
        while (indexes.next()) {
          String current = indexes.getString("INDEX_NAME");
          if (indexName.equalsIgnoreCase(current)) {
            return true;
          }
        }
        return false;
      }
    }
  }
}
