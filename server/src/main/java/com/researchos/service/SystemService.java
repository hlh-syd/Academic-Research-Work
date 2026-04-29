package com.researchos.service;

import com.researchos.dto.ApiDtos.SystemTimeResponse;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.springframework.stereotype.Service;

@Service
public class SystemService {
  private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
  private static final DateTimeFormatter DISPLAY = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(BEIJING);

  public SystemTimeResponse time() {
    Instant now = Instant.now();
    return new SystemTimeResponse(
        now.toEpochMilli(),
        now.toString(),
        BEIJING.getId(),
        DISPLAY.format(now)
    );
  }
}
