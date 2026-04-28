package com.researchos.support;

import java.time.Instant;
import java.util.List;

public record ApiResponse<T>(boolean success, T data, String message, String code, List<String> details, Instant timestamp) {
  public static <T> ApiResponse<T> ok(T data) {
    return new ApiResponse<>(true, data, null, null, List.of(), Instant.now());
  }

  public static <T> ApiResponse<T> fail(String message) {
    return fail("ERROR", message, List.of());
  }

  public static <T> ApiResponse<T> fail(String code, String message, List<String> details) {
    return new ApiResponse<>(false, null, message, code, details == null ? List.of() : details, Instant.now());
  }
}
