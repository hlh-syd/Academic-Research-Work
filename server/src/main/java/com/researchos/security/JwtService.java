package com.researchos.security;

import com.researchos.config.ResearchOsProperties;
import com.researchos.support.ApiException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
  private final ResearchOsProperties properties;

  public JwtService(ResearchOsProperties properties) {
    this.properties = properties;
  }

  public String issue(long userId) {
    long exp = Instant.now().getEpochSecond() + properties.tokenTtlSeconds();
    String header = b64("{\"alg\":\"HS256\",\"typ\":\"JWT\"}");
    String payload = b64("{\"sub\":" + userId + ",\"exp\":" + exp + "}");
    return header + "." + payload + "." + sign(header + "." + payload);
  }

  public long verify(String token) {
    String[] parts = token == null ? new String[0] : token.split("\\.");
    if (parts.length != 3 || !sign(parts[0] + "." + parts[1]).equals(parts[2])) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "登录状态无效");
    }
    String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
    long exp = extractLong(payload, "\"exp\":");
    if (Instant.now().getEpochSecond() > exp) {
      throw new ApiException(HttpStatus.UNAUTHORIZED, "登录已过期");
    }
    return extractLong(payload, "\"sub\":");
  }

  private String sign(String data) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(properties.jwtSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
      return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
    } catch (Exception ex) {
      throw new IllegalStateException("无法生成登录签名", ex);
    }
  }

  private String b64(String value) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
  }

  private long extractLong(String json, String key) {
    int start = json.indexOf(key);
    if (start < 0) throw new ApiException(HttpStatus.UNAUTHORIZED, "登录状态无效");
    start += key.length();
    int end = start;
    while (end < json.length() && Character.isDigit(json.charAt(end))) end++;
    return Long.parseLong(json.substring(start, end));
  }
}
