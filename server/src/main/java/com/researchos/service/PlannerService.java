package com.researchos.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.researchos.dto.ApiDtos.*;
import com.researchos.entity.FocusSessionEntity;
import com.researchos.entity.PlannerCheckinEntity;
import com.researchos.entity.PlannerTaskEntity;
import com.researchos.mapper.FocusSessionMapper;
import com.researchos.mapper.PlannerCheckinMapper;
import com.researchos.mapper.PlannerTaskMapper;
import com.researchos.support.ApiException;
import com.researchos.support.DtoMapper;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlannerService {
  private final PlannerTaskMapper plannerTaskMapper;
  private final FocusSessionMapper focusSessionMapper;
  private final PlannerCheckinMapper plannerCheckinMapper;

  public PlannerService(
      PlannerTaskMapper plannerTaskMapper,
      FocusSessionMapper focusSessionMapper,
      PlannerCheckinMapper plannerCheckinMapper) {
    this.plannerTaskMapper = plannerTaskMapper;
    this.focusSessionMapper = focusSessionMapper;
    this.plannerCheckinMapper = plannerCheckinMapper;
  }

  public List<PlannerTaskDTO> tasks(Long userId) {
    return plannerTaskMapper.selectList(new LambdaQueryWrapper<PlannerTaskEntity>()
            .eq(PlannerTaskEntity::getUserId, userId)
            .orderByAsc(PlannerTaskEntity::getDone, PlannerTaskEntity::getSortNo)
            .orderByDesc(PlannerTaskEntity::getCreatedAt))
        .stream()
        .map(DtoMapper::task)
        .toList();
  }

  @Transactional
  public PlannerTaskDTO createTask(Long userId, PlannerTaskRequest request) {
    PlannerTaskEntity entity = new PlannerTaskEntity();
    entity.setUserId(userId);
    entity.setTitle(request.title());
    entity.setDone(0);
    plannerTaskMapper.insert(entity);
    return taskById(entity.getId(), userId);
  }

  @Transactional
  public PlannerTaskDTO updateTask(Long userId, Long taskId, PlannerTaskUpdateRequest request) {
    if (request.title() == null && request.done() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "At least one of title or done is required");
    }
    int updated = plannerTaskMapper.update(
        null,
        new LambdaUpdateWrapper<PlannerTaskEntity>()
            .set(request.title() != null && !request.title().isBlank(), PlannerTaskEntity::getTitle, request.title() == null ? null : request.title().trim())
            .set(request.done() != null, PlannerTaskEntity::getDone, request.done() == null ? null : (request.done() ? 1 : 0))
            .eq(PlannerTaskEntity::getId, taskId)
            .eq(PlannerTaskEntity::getUserId, userId));
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "Task not found");
    return taskById(taskId, userId);
  }

  @Transactional
  public DeleteResponse deleteTask(Long userId, Long taskId) {
    int deleted = plannerTaskMapper.delete(new LambdaQueryWrapper<PlannerTaskEntity>()
        .eq(PlannerTaskEntity::getId, taskId)
        .eq(PlannerTaskEntity::getUserId, userId));
    if (deleted == 0) throw new ApiException(HttpStatus.NOT_FOUND, "Task not found");
    return new DeleteResponse(true);
  }

  @Transactional
  public FocusSessionDTO startFocus(Long userId, FocusStartRequest request) {
    FocusSessionEntity entity = new FocusSessionEntity();
    entity.setUserId(userId);
    entity.setMode("POMODORO");
    entity.setPlannedSeconds(request.plannedSeconds() == null ? 1500 : request.plannedSeconds());
    entity.setActualSeconds(0);
    entity.setStatus("RUNNING");
    focusSessionMapper.insert(entity);
    return focusById(entity.getId(), userId);
  }

  @Transactional
  public FocusSessionDTO finishFocus(Long userId, Long sessionId, FocusFinishRequest request) {
    int updated = focusSessionMapper.update(
        null,
        new LambdaUpdateWrapper<FocusSessionEntity>()
            .set(FocusSessionEntity::getActualSeconds, request.actualSeconds() == null ? 0 : request.actualSeconds())
            .set(FocusSessionEntity::getStatus, "FINISHED")
            .setSql("ended_at = CURRENT_TIMESTAMP")
            .eq(FocusSessionEntity::getId, sessionId)
            .eq(FocusSessionEntity::getUserId, userId));
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "Focus session not found");
    return focusById(sessionId, userId);
  }

  @Transactional
  public CheckinDTO checkin(Long userId, CheckinRequest request) {
    LocalDate date = request.checkinDate() == null ? LocalDate.now() : request.checkinDate();
    PlannerCheckinEntity existing = plannerCheckinMapper.selectOne(new LambdaQueryWrapper<PlannerCheckinEntity>()
        .eq(PlannerCheckinEntity::getUserId, userId)
        .eq(PlannerCheckinEntity::getCheckinDate, date)
        .last("LIMIT 1"));
    if (existing == null) {
      PlannerCheckinEntity entity = new PlannerCheckinEntity();
      entity.setUserId(userId);
      entity.setCheckinDate(date);
      entity.setNote(request.note() == null ? "" : request.note());
      plannerCheckinMapper.insert(entity);
    } else {
      plannerCheckinMapper.update(
          null,
          new LambdaUpdateWrapper<PlannerCheckinEntity>()
              .set(PlannerCheckinEntity::getNote, request.note() == null ? "" : request.note())
              .setSql("created_at = CURRENT_TIMESTAMP")
              .eq(PlannerCheckinEntity::getId, existing.getId()));
    }
    return checkinByDate(userId, date);
  }

  public List<CheckinDTO> checkins(Long userId) {
    return plannerCheckinMapper.selectList(new LambdaQueryWrapper<PlannerCheckinEntity>()
            .eq(PlannerCheckinEntity::getUserId, userId)
            .orderByDesc(PlannerCheckinEntity::getCheckinDate)
            .last("LIMIT 60"))
        .stream()
        .map(DtoMapper::checkin)
        .toList();
  }

  private PlannerTaskDTO taskById(Long taskId, Long userId) {
    PlannerTaskEntity row = plannerTaskMapper.selectOne(new LambdaQueryWrapper<PlannerTaskEntity>()
        .eq(PlannerTaskEntity::getId, taskId)
        .eq(PlannerTaskEntity::getUserId, userId)
        .last("LIMIT 1"));
    if (row == null) throw new ApiException(HttpStatus.NOT_FOUND, "Task not found");
    return DtoMapper.task(row);
  }

  private FocusSessionDTO focusById(Long sessionId, Long userId) {
    FocusSessionEntity row = focusSessionMapper.selectOne(new LambdaQueryWrapper<FocusSessionEntity>()
        .eq(FocusSessionEntity::getId, sessionId)
        .eq(FocusSessionEntity::getUserId, userId)
        .last("LIMIT 1"));
    if (row == null) throw new ApiException(HttpStatus.NOT_FOUND, "Focus session not found");
    return DtoMapper.focus(row);
  }

  private CheckinDTO checkinByDate(Long userId, LocalDate date) {
    PlannerCheckinEntity row = plannerCheckinMapper.selectOne(new LambdaQueryWrapper<PlannerCheckinEntity>()
        .eq(PlannerCheckinEntity::getUserId, userId)
        .eq(PlannerCheckinEntity::getCheckinDate, date)
        .last("LIMIT 1"));
    if (row == null) throw new ApiException(HttpStatus.NOT_FOUND, "Check-in not found");
    return DtoMapper.checkin(row);
  }
}
