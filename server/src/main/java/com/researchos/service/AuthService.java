package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.researchos.config.ResearchOsProperties;
import com.researchos.dto.ApiDtos.*;
import com.researchos.entity.OauthAccountEntity;
import com.researchos.entity.UserEntity;
import com.researchos.entity.UserPreferenceEntity;
import com.researchos.entity.UserProfileEntity;
import com.researchos.mapper.OauthAccountMapper;
import com.researchos.mapper.UserMapper;
import com.researchos.mapper.UserPreferenceMapper;
import com.researchos.mapper.UserProfileMapper;
import com.researchos.security.JwtService;
import com.researchos.support.ApiException;
import com.researchos.support.DtoMapper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class AuthService {
  private static final List<String> ALLOWED_AVATAR_TYPES = List.of("image/jpeg", "image/png", "image/webp", "image/gif");

  private final UserMapper userMapper;
  private final UserProfileMapper userProfileMapper;
  private final UserPreferenceMapper userPreferenceMapper;
  private final OauthAccountMapper oauthAccountMapper;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final ResearchOsProperties properties;
  private final NotificationService notificationService;

  public AuthService(
      UserMapper userMapper,
      UserProfileMapper userProfileMapper,
      UserPreferenceMapper userPreferenceMapper,
      OauthAccountMapper oauthAccountMapper,
      PasswordEncoder passwordEncoder,
      JwtService jwtService,
      ResearchOsProperties properties,
      NotificationService notificationService) {
    this.userMapper = userMapper;
    this.userProfileMapper = userProfileMapper;
    this.userPreferenceMapper = userPreferenceMapper;
    this.oauthAccountMapper = oauthAccountMapper;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.properties = properties;
    this.notificationService = notificationService;
  }

  @Transactional
  public LoginResponse login(UserDTO request) {
    bootstrapAdmin();
    UserEntity user = userMapper.selectOne(new LambdaQueryWrapper<UserEntity>()
        .eq(UserEntity::getUsername, request.username())
        .last("LIMIT 1"));
    if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
    }
    ensureProfile(user.getId());
    ensurePreference(user.getId());
    return new LoginResponse(jwtService.issue(user.getId()), me(user.getId()));
  }

  public MeResponse me(Long userId) {
    UserEntity user = userMapper.selectById(userId);
    if (user == null) throw new ApiException(HttpStatus.NOT_FOUND, "User not found");
    ensureProfile(userId);
    ensurePreference(userId);
    UserProfileEntity profile = userProfileMapper.selectById(userId);
    List<OAuthAccountDTO> accounts = oauthAccountMapper.selectList(new LambdaQueryWrapper<OauthAccountEntity>()
            .eq(OauthAccountEntity::getUserId, userId)
            .orderByDesc(OauthAccountEntity::getLinkedAt))
        .stream()
        .map(DtoMapper::oauth)
        .toList();
    return new MeResponse(DtoMapper.userProfile(user, profile), accounts);
  }

  @Transactional
  public MeResponse updateProfile(Long userId, ProfileUpdateRequest request) {
    String avatarUrl = blankToNull(request.avatarUrl());
    userMapper.update(
        null,
        new LambdaUpdateWrapper<UserEntity>()
            .set(UserEntity::getDisplayName, request.displayName())
            .eq(UserEntity::getId, userId));
    ensureProfile(userId);
    userProfileMapper.update(
        null,
        new LambdaUpdateWrapper<UserProfileEntity>()
            .set(UserProfileEntity::getBio, nullToEmpty(request.bio()))
            .set(UserProfileEntity::getResearchDirection, nullToEmpty(request.bio()))
            .set(avatarUrl != null, UserProfileEntity::getAvatarUrl, avatarUrl)
            .eq(UserProfileEntity::getUserId, userId));
    notificationService.create(userId, "profile.updated", "Profile updated", "Your profile information was saved.", "profile", String.valueOf(userId), null);
    return me(userId);
  }

  public UserPreferenceDTO preferences(Long userId) {
    ensurePreference(userId);
    return DtoMapper.preference(userPreferenceMapper.selectById(userId));
  }

  @Transactional
  public UserPreferenceDTO updatePreferences(Long userId, PreferenceUpdateRequest request) {
    ensurePreference(userId);
    String theme = normalizedTheme(request.theme());
    userPreferenceMapper.update(
        null,
        new LambdaUpdateWrapper<UserPreferenceEntity>()
            .set(theme != null, UserPreferenceEntity::getTheme, theme)
            .set(request.notificationsEnabled() != null, UserPreferenceEntity::getNotificationsEnabled, boolInt(request.notificationsEnabled()))
            .eq(UserPreferenceEntity::getUserId, userId));
    return preferences(userId);
  }

  @Transactional
  public PasswordChangeResponse changePassword(Long userId, PasswordChangeRequest request) {
    UserEntity user = userMapper.selectById(userId);
    if (user == null) throw new ApiException(HttpStatus.NOT_FOUND, "User not found");
    if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Current password is incorrect");
    }
    if (request.currentPassword().equals(request.newPassword())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "New password must be different");
    }
    userMapper.update(
        null,
        new LambdaUpdateWrapper<UserEntity>()
            .set(UserEntity::getPasswordHash, passwordEncoder.encode(request.newPassword()))
            .eq(UserEntity::getId, userId));
    notificationService.create(userId, "security.password_changed", "Password changed", "Your account password was updated.", "profile", String.valueOf(userId), null);
    return new PasswordChangeResponse(true);
  }

  @Transactional
  public AvatarResponse saveAvatar(Long userId, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Avatar file is required");
    }
    if (file.getSize() > properties.maxAvatarBytes()) {
      throw new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "Avatar must be <= 1MB");
    }
    String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
    if (!ALLOWED_AVATAR_TYPES.contains(contentType)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Avatar type must be JPG/PNG/WEBP/GIF");
    }

    try {
      Path dir = Paths.get(properties.uploadDir(), "avatars").toAbsolutePath().normalize();
      Files.createDirectories(dir);
      String filename = userId + "-" + System.currentTimeMillis() + extensionFor(contentType);
      Path target = dir.resolve(filename).normalize();
      if (!target.startsWith(dir)) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid avatar filename");
      }
      file.transferTo(target);
      String url = "/api/v1/public/users/" + userId + "/avatar?v=" + System.currentTimeMillis();
      ensureProfile(userId);
      userProfileMapper.update(
          null,
          new LambdaUpdateWrapper<UserProfileEntity>()
              .set(UserProfileEntity::getAvatarUrl, url)
              .set(UserProfileEntity::getAvatarPath, target.toString())
              .eq(UserProfileEntity::getUserId, userId));
      return new AvatarResponse(url, properties.maxAvatarBytes());
    } catch (IOException ex) {
      throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Avatar save failed");
    }
  }

  public AvatarFile loadAvatar(Long targetUserId) {
    UserProfileEntity profile = userProfileMapper.selectById(targetUserId);
    if (profile == null || profile.getAvatarPath() == null || profile.getAvatarPath().isBlank()) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Avatar not found");
    }
    Path path = Paths.get(profile.getAvatarPath()).toAbsolutePath().normalize();
    Path avatarRoot = Paths.get(properties.uploadDir(), "avatars").toAbsolutePath().normalize();
    if (!path.startsWith(avatarRoot) || !Files.exists(path) || !Files.isRegularFile(path)) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Avatar file not found");
    }
    try {
      String contentType = Files.probeContentType(path);
      MediaType mediaType = contentType == null ? MediaType.APPLICATION_OCTET_STREAM : MediaType.parseMediaType(contentType);
      return new AvatarFile(new FileSystemResource(path), mediaType, Files.size(path));
    } catch (IOException ex) {
      throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Avatar read failed");
    }
  }

  @Transactional
  public OAuthAccountDTO linkOauth(Long userId, String provider, OAuthLinkRequest request) {
    String normalized = provider == null ? "" : provider.toLowerCase();
    if (!List.of("wechat", "feishu").contains(normalized)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Provider must be wechat or feishu");
    }
    OauthAccountEntity existing = oauthAccountMapper.selectOne(new LambdaQueryWrapper<OauthAccountEntity>()
        .eq(OauthAccountEntity::getUserId, userId)
        .eq(OauthAccountEntity::getProvider, normalized)
        .last("LIMIT 1"));

    String externalUserId = blankToNull(request.externalUserId()) == null ? normalized + "-" + userId : request.externalUserId().trim();
    String displayName = blankToNull(request.displayName()) == null ? normalized : request.displayName().trim();

    if (existing == null) {
      OauthAccountEntity entity = new OauthAccountEntity();
      entity.setUserId(userId);
      entity.setProvider(normalized);
      entity.setExternalUserId(externalUserId);
      entity.setDisplayName(displayName);
      oauthAccountMapper.insert(entity);
      notificationService.create(userId, "oauth.linked", "Third-party account linked", "Linked " + normalized + " successfully.", "profile", normalized, null);
      return DtoMapper.oauth(entity);
    }

    oauthAccountMapper.update(
        null,
        new LambdaUpdateWrapper<OauthAccountEntity>()
            .set(OauthAccountEntity::getExternalUserId, externalUserId)
            .set(OauthAccountEntity::getDisplayName, displayName)
            .setSql("linked_at = CURRENT_TIMESTAMP")
            .eq(OauthAccountEntity::getId, existing.getId()));
    existing.setExternalUserId(externalUserId);
    existing.setDisplayName(displayName);
    notificationService.create(userId, "oauth.linked", "Third-party account linked", "Linked " + normalized + " successfully.", "profile", normalized, null);
    return DtoMapper.oauth(existing);
  }

  private void bootstrapAdmin() {
    long count = userMapper.selectCount(new LambdaQueryWrapper<>());
    if (count > 0) return;
    UserEntity user = new UserEntity();
    user.setUsername("admin");
    user.setPasswordHash(passwordEncoder.encode("admin123"));
    user.setDisplayName("Research Admin");
    user.setRole("ADMIN");
    user.setStatus("ACTIVE");
    userMapper.insert(user);

    UserProfileEntity profile = new UserProfileEntity();
    profile.setUserId(user.getId());
    profile.setBio("Tumor immunology, single-cell analysis, knowledge-base-driven workflows.");
    profile.setResearchDirection("Tumor immunology, single-cell analysis, knowledge-base-driven workflows.");
    userProfileMapper.insert(profile);
    ensurePreference(user.getId());
  }

  private void ensureProfile(Long userId) {
    if (userProfileMapper.selectById(userId) == null) {
      UserProfileEntity profile = new UserProfileEntity();
      profile.setUserId(userId);
      userProfileMapper.insert(profile);
    }
  }

  private void ensurePreference(Long userId) {
    if (userPreferenceMapper.selectById(userId) == null) {
      UserPreferenceEntity entity = new UserPreferenceEntity();
      entity.setUserId(userId);
      entity.setTheme("light");
      entity.setNotificationsEnabled(1);
      entity.setTimezone("Asia/Shanghai");
      userPreferenceMapper.insert(entity);
    }
  }

  private String extensionFor(String contentType) {
    return switch (contentType) {
      case "image/png" -> ".png";
      case "image/webp" -> ".webp";
      case "image/gif" -> ".gif";
      default -> ".jpg";
    };
  }

  private String nullToEmpty(String value) {
    return value == null ? "" : value.trim();
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value;
  }

  private String normalizedTheme(String value) {
    if (value == null || value.isBlank()) return null;
    String theme = value.trim().toLowerCase();
    if (!List.of("light", "dark").contains(theme)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "Theme must be light or dark");
    }
    return theme;
  }

  private Integer boolInt(Boolean value) {
    return value != null && value ? 1 : 0;
  }

  public record AvatarFile(Resource resource, MediaType mediaType, long contentLength) {}
}
