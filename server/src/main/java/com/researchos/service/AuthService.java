package com.researchos.service;

import com.researchos.config.ResearchOsProperties;
import com.researchos.dto.ApiDtos.*;
import com.researchos.security.JwtService;
import com.researchos.support.ApiException;
import com.researchos.support.Db;
import com.researchos.support.DtoMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AuthService {
  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final ResearchOsProperties properties;

  public AuthService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, JwtService jwtService, ResearchOsProperties properties) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.properties = properties;
  }

  @Transactional
  public LoginResponse login(UserDTO request) {
    bootstrapAdmin();
    Map<String, Object> user = findUser(request.username());
    if (user == null || !passwordEncoder.matches(request.password(), String.valueOf(user.get("passwordHash")))) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "账号或密码错误");
    }
    Long userId = ((Number) user.get("id")).longValue();
    ensureProfile(userId);
    return new LoginResponse(jwtService.issue(userId), me(userId));
  }

  public MeResponse me(Long userId) {
    Map<String, Object> user = jdbc.queryForObject("""
        SELECT u.id, u.username, u.display_name, u.email, u.role, u.status,
               p.avatar_url, p.bio, p.research_direction
        FROM users u LEFT JOIN user_profiles p ON p.user_id = u.id
        WHERE u.id = ?
        """, (rs, rowNum) -> Db.row(rs), userId);
    List<OAuthAccountDTO> accounts = jdbc.query("SELECT provider, external_user_id, display_name, linked_at FROM oauth_accounts WHERE user_id = ?",
        (rs, rowNum) -> DtoMapper.oauth(Db.row(rs)), userId);
    return new MeResponse(DtoMapper.userProfile(user), accounts);
  }

  @Transactional
  public MeResponse updateProfile(Long userId, ProfileUpdateRequest request) {
    jdbc.update("UPDATE users SET display_name = ? WHERE id = ?", request.displayName(), userId);
    ensureProfile(userId);
    jdbc.update("UPDATE user_profiles SET bio = ?, research_direction = ?, avatar_url = COALESCE(?, avatar_url) WHERE user_id = ?",
        nullToEmpty(request.bio()), nullToEmpty(request.bio()), blankToNull(request.avatarUrl()), userId);
    return me(userId);
  }

  @Transactional
  public AvatarResponse saveAvatar(Long userId, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "头像文件不能为空");
    }
    try {
      Path dir = Paths.get(properties.uploadDir(), "avatars").toAbsolutePath().normalize();
      Files.createDirectories(dir);
      String original = file.getOriginalFilename() == null ? "avatar" : file.getOriginalFilename().replaceAll("[^a-zA-Z0-9._-]", "_");
      String filename = userId + "-" + System.currentTimeMillis() + "-" + original;
      Path target = dir.resolve(filename).normalize();
      if (!target.startsWith(dir)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "非法文件名");
      }
      file.transferTo(target);
      String url = "/" + properties.uploadDir().replace("\\", "/") + "/avatars/" + filename;
      ensureProfile(userId);
      jdbc.update("UPDATE user_profiles SET avatar_url = ? WHERE user_id = ?", url, userId);
      return new AvatarResponse(url);
    } catch (IOException ex) {
      throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "头像保存失败");
    }
  }

  @Transactional
  public OAuthAccountDTO linkOauth(Long userId, String provider, OAuthLinkRequest request) {
    String normalized = provider.toLowerCase();
    if (!List.of("wechat", "feishu").contains(normalized)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "仅支持 wechat 或 feishu");
    }
    String externalUserId = blankToNull(request.externalUserId()) == null ? normalized + "-" + userId : request.externalUserId();
    String displayName = blankToNull(request.displayName()) == null ? normalized : request.displayName();
    jdbc.update("""
        INSERT INTO oauth_accounts (user_id, provider, external_user_id, display_name)
        VALUES (?, ?, ?, ?)
        ON DUPLICATE KEY UPDATE external_user_id = VALUES(external_user_id), display_name = VALUES(display_name), linked_at = CURRENT_TIMESTAMP
        """, userId, normalized, externalUserId, displayName);
    return jdbc.queryForObject("SELECT provider, external_user_id, display_name, linked_at FROM oauth_accounts WHERE user_id = ? AND provider = ?",
        (rs, rowNum) -> DtoMapper.oauth(Db.row(rs)), userId, normalized);
  }

  private void bootstrapAdmin() {
    Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
    if (count != null && count > 0) return;
    KeyHolder keyHolder = new GeneratedKeyHolder();
    jdbc.update(connection -> {
      PreparedStatement ps = connection.prepareStatement(
          "INSERT INTO users (username, password_hash, display_name, role) VALUES (?, ?, ?, ?)",
          Statement.RETURN_GENERATED_KEYS);
      ps.setString(1, "admin");
      ps.setString(2, passwordEncoder.encode("admin123"));
      ps.setString(3, "Research Admin");
      ps.setString(4, "ADMIN");
      return ps;
    }, keyHolder);
    long userId = keyHolder.getKey().longValue();
    jdbc.update("INSERT INTO user_profiles (user_id, bio, research_direction) VALUES (?, ?, ?)",
        userId, "肿瘤免疫、单细胞分析、知识库驱动研究流程。", "肿瘤免疫、单细胞分析、知识库驱动研究流程。");
  }

  private void ensureProfile(Long userId) {
    Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM user_profiles WHERE user_id = ?", Integer.class, userId);
    if (count == null || count == 0) {
      jdbc.update("INSERT INTO user_profiles (user_id) VALUES (?)", userId);
    }
  }

  private Map<String, Object> findUser(String username) {
    List<Map<String, Object>> rows = jdbc.query("SELECT id, username, password_hash, display_name, email, role, status FROM users WHERE username = ?",
        (rs, rowNum) -> Db.row(rs), username);
    return rows.isEmpty() ? null : rows.get(0);
  }

  private String nullToEmpty(String value) {
    return value == null ? "" : value.trim();
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
