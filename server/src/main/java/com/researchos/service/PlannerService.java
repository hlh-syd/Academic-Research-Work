package com.researchos.service;

import com.researchos.dto.ApiDtos.*;
import com.researchos.support.ApiException;
import com.researchos.support.Db;
import com.researchos.support.DtoMapper;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PlannerService {
  private final JdbcTemplate jdbc;

  public PlannerService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public List<PlannerTaskDTO> tasks(Long userId) {
    return jdbc.query("SELECT * FROM planner_tasks WHERE user_id = ? ORDER BY done, sort_no, created_at DESC", (rs, rowNum) -> DtoMapper.task(Db.row(rs)), userId);
  }

  @Transactional
  public PlannerTaskDTO createTask(Long userId, PlannerTaskRequest request) {
    jdbc.update("INSERT INTO planner_tasks (user_id, title) VALUES (?, ?)", userId, request.title());
    return taskById(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class), userId);
  }

  @Transactional
  public PlannerTaskDTO updateTask(Long userId, Long taskId, PlannerTaskUpdateRequest request) {
    if (request.title() == null && request.done() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "至少需要提供 title 或 done");
    }
    int updated = jdbc.update("""
        UPDATE planner_tasks
        SET title = COALESCE(?, title), done = COALESCE(?, done)
        WHERE id = ? AND user_id = ?
        """, blankToNull(request.title()), request.done(), taskId, userId);
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "任务不存在");
    return taskById(taskId, userId);
  }

  @Transactional
  public DeleteResponse deleteTask(Long userId, Long taskId) {
    int deleted = jdbc.update("DELETE FROM planner_tasks WHERE id = ? AND user_id = ?", taskId, userId);
    if (deleted == 0) throw new ApiException(HttpStatus.NOT_FOUND, "任务不存在");
    return new DeleteResponse(true);
  }

  @Transactional
  public FocusSessionDTO startFocus(Long userId, FocusStartRequest request) {
    int seconds = request.plannedSeconds() == null ? 1500 : request.plannedSeconds();
    jdbc.update("INSERT INTO focus_sessions (user_id, mode, planned_seconds) VALUES (?, ?, ?)", userId, "POMODORO", seconds);
    return focusById(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class), userId);
  }

  @Transactional
  public FocusSessionDTO finishFocus(Long userId, Long sessionId, FocusFinishRequest request) {
    int actual = request.actualSeconds() == null ? 0 : request.actualSeconds();
    int updated = jdbc.update("UPDATE focus_sessions SET actual_seconds = ?, ended_at = CURRENT_TIMESTAMP, status = ? WHERE id = ? AND user_id = ?",
        actual, "FINISHED", sessionId, userId);
    if (updated == 0) throw new ApiException(HttpStatus.NOT_FOUND, "专注记录不存在");
    return focusById(sessionId, userId);
  }

  @Transactional
  public CheckinDTO checkin(Long userId, CheckinRequest request) {
    LocalDate date = request.checkinDate() == null ? LocalDate.now() : request.checkinDate();
    String note = request.note() == null ? "" : request.note();
    jdbc.update("""
        INSERT INTO planner_checkins (user_id, checkin_date, note)
        VALUES (?, ?, ?)
        ON DUPLICATE KEY UPDATE note = VALUES(note), created_at = CURRENT_TIMESTAMP
        """, userId, date, note);
    return checkinByDate(userId, date);
  }

  public List<CheckinDTO> checkins(Long userId) {
    return jdbc.query("SELECT * FROM planner_checkins WHERE user_id = ? ORDER BY checkin_date DESC LIMIT 60", (rs, rowNum) -> DtoMapper.checkin(Db.row(rs)), userId);
  }

  private PlannerTaskDTO taskById(Long taskId, Long userId) {
    List<PlannerTaskDTO> rows = jdbc.query("SELECT * FROM planner_tasks WHERE id = ? AND user_id = ?", (rs, rowNum) -> DtoMapper.task(Db.row(rs)), taskId, userId);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "任务不存在");
    return rows.get(0);
  }

  private FocusSessionDTO focusById(Long sessionId, Long userId) {
    List<FocusSessionDTO> rows = jdbc.query("SELECT * FROM focus_sessions WHERE id = ? AND user_id = ?", (rs, rowNum) -> DtoMapper.focus(Db.row(rs)), sessionId, userId);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "专注记录不存在");
    return rows.get(0);
  }

  private CheckinDTO checkinByDate(Long userId, LocalDate date) {
    List<CheckinDTO> rows = jdbc.query("SELECT * FROM planner_checkins WHERE user_id = ? AND checkin_date = ?", (rs, rowNum) -> DtoMapper.checkin(Db.row(rs)), userId, date);
    if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "打卡记录不存在");
    return rows.get(0);
  }

  private String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.trim();
  }
}
