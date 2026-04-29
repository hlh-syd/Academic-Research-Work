package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.researchos.dto.ApiDtos.NotificationDTO;
import com.researchos.dto.ApiDtos.NotificationListResponse;
import com.researchos.dto.ApiDtos.NotificationReadAllResponse;
import com.researchos.dto.ApiDtos.NotificationReadResponse;
import com.researchos.entity.UserNotificationEntity;
import com.researchos.entity.UserPreferenceEntity;
import com.researchos.mapper.UserNotificationMapper;
import com.researchos.mapper.UserPreferenceMapper;
import com.researchos.support.ApiException;
import com.researchos.support.DtoMapper;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
  private final UserNotificationMapper userNotificationMapper;
  private final UserPreferenceMapper userPreferenceMapper;

  public NotificationService(UserNotificationMapper userNotificationMapper, UserPreferenceMapper userPreferenceMapper) {
    this.userNotificationMapper = userNotificationMapper;
    this.userPreferenceMapper = userPreferenceMapper;
  }

  public NotificationListResponse list(Long userId) {
    List<NotificationDTO> items = userNotificationMapper.selectList(new LambdaQueryWrapper<UserNotificationEntity>()
            .eq(UserNotificationEntity::getUserId, userId)
            .orderByDesc(UserNotificationEntity::getCreatedAt, UserNotificationEntity::getId)
            .last("LIMIT 20"))
        .stream()
        .map(DtoMapper::notification)
        .toList();
    return new NotificationListResponse(items, unreadCount(userId));
  }

  @Transactional
  public NotificationReadResponse markRead(Long userId, Long id) {
    UserNotificationEntity entity = userNotificationMapper.selectOne(new LambdaQueryWrapper<UserNotificationEntity>()
        .eq(UserNotificationEntity::getId, id)
        .eq(UserNotificationEntity::getUserId, userId)
        .last("LIMIT 1"));
    if (entity == null) {
      throw new ApiException(HttpStatus.NOT_FOUND, "Notification not found");
    }
    if (entity.getReadAt() == null) {
      userNotificationMapper.update(
          null,
          new LambdaUpdateWrapper<UserNotificationEntity>()
              .set(UserNotificationEntity::getReadAt, LocalDateTime.now())
              .eq(UserNotificationEntity::getId, id)
              .eq(UserNotificationEntity::getUserId, userId));
    }
    return new NotificationReadResponse(id, true, unreadCount(userId));
  }

  @Transactional
  public NotificationReadAllResponse markAllRead(Long userId) {
    int updated = userNotificationMapper.update(
        null,
        new LambdaUpdateWrapper<UserNotificationEntity>()
            .set(UserNotificationEntity::getReadAt, LocalDateTime.now())
            .isNull(UserNotificationEntity::getReadAt)
            .eq(UserNotificationEntity::getUserId, userId));
    return new NotificationReadAllResponse(updated, unreadCount(userId));
  }

  @Transactional
  public void create(Long userId, String type, String title, String content, String route, String payloadRef, String payloadJson) {
    UserPreferenceEntity preference = userPreferenceMapper.selectById(userId);
    if (preference != null && DtoMapper.bool(preference.getNotificationsEnabled()) == Boolean.FALSE) {
      return;
    }

    UserNotificationEntity entity = new UserNotificationEntity();
    entity.setUserId(userId);
    entity.setType(type);
    entity.setTitle(title);
    entity.setContent(content);
    entity.setRoute(route);
    entity.setPayloadRef(payloadRef);
    entity.setPayloadJson(payloadJson);
    userNotificationMapper.insert(entity);
  }

  public int unreadCount(Long userId) {
    return Math.toIntExact(userNotificationMapper.selectCount(new LambdaQueryWrapper<UserNotificationEntity>()
        .eq(UserNotificationEntity::getUserId, userId)
        .isNull(UserNotificationEntity::getReadAt)));
  }
}
