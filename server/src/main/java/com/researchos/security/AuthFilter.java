package com.researchos.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.researchos.support.ApiException;
import com.researchos.support.ApiResponse;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class AuthFilter extends OncePerRequestFilter {
  private final JwtService jwtService;
  private final ObjectMapper objectMapper;

  public AuthFilter(JwtService jwtService, ObjectMapper objectMapper) {
    this.jwtService = jwtService;
    this.objectMapper = objectMapper;
  }

  @Override
  protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String path = request.getRequestURI();
    if ("OPTIONS".equalsIgnoreCase(request.getMethod())
        || path.equals("/api/v1/auth/login")
        || path.equals("/api/v1/health")
        || path.startsWith("/api/v1/public/")
        || path.startsWith("/swagger-ui")
        || path.startsWith("/api-docs")
        || path.startsWith("/v3/api-docs")) {
      chain.doFilter(request, response);
      return;
    }
    if (!path.startsWith("/api/v1/")) {
      chain.doFilter(request, response);
      return;
    }
    try {
      String header = request.getHeader("Authorization");
      if (header == null || !header.startsWith("Bearer ")) {
        throw new ApiException(org.springframework.http.HttpStatus.UNAUTHORIZED, "请先登录");
      }
      request.setAttribute("userId", jwtService.verify(header.substring(7)));
      chain.doFilter(request, response);
    } catch (ApiException ex) {
      response.setStatus(ex.status().value());
      response.setContentType(MediaType.APPLICATION_JSON_VALUE);
      response.setCharacterEncoding("UTF-8");
      response.getWriter().write(objectMapper.writeValueAsString(ApiResponse.fail(ex.getMessage())));
    }
  }
}

