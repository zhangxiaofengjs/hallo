package com.hallo.fw.config;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.hallo.fw.util.FWLogUtil;
import com.hallo.fw.util.FWString;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * JWT 签发与校验。
 *
 * <p>签名密钥从配置注入（application.yml 的 <code>hallo.jwt.secret</code>，可用环境变量
 * @author zhangxiaofeng
 * @create 2025年10月11日 13:58:50
 */
@Component
public class JwtUtil {
  private static final long EXPIRATION = 86400000 * 7; // 7天

  private final SecretKey key;

  public JwtUtil(@Value("${hallo.jwt.secret}") String secret) {
    // 先去除首尾半/全角空格，避免环境变量误带空白；密钥缺失无安全默认值，必须启动即失败，同时记录统一日志便于排查
    String trimmed = FWString.trimHalfFullWidthSpace(secret);
    if (FWString.isNullOrEmpty(trimmed)) {
      FWLogUtil.error("JWT 密钥未配置：请在 application.yml 或环境变量 HALLO_JWT_SECRET 中提供固定签名密钥，服务将终止启动");
      throw new IllegalArgumentException("hallo.jwt.secret 未配置：请在 application.yml 或环境变量 HALLO_JWT_SECRET 中提供固定签名密钥");
    }
    // HS256 要求密钥至少 32 字节；
    byte[] secretBytes = trimmed.getBytes(StandardCharsets.UTF_8);
    if (secretBytes.length < 32) {
      FWLogUtil.error("JWT 密钥过短：HS256 要求至少 32 字节（UTF-8），当前 " + secretBytes.length + " 字节，服务将终止启动");
      throw new IllegalArgumentException("hallo.jwt.secret 长度不足：HS256 要求密钥至少 32 字节，请提供足够长的固定签名密钥");
    }
    this.key = Keys.hmacShaKeyFor(secretBytes);
  }

  public String createToken(String uid) {
    return Jwts.builder()
        .setSubject(uid)
        .setExpiration(new Date(System.currentTimeMillis() + EXPIRATION))
        .signWith(key)
        .compact();
  }

  public Claims parseToken(String token) {
    return Jwts.parserBuilder()
        .setSigningKey(key)
        .build()
        .parseClaimsJws(token)
        .getBody();
  }
}
