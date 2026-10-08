package com.hallo.fw.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseCookie.ResponseCookieBuilder;
import org.springframework.stereotype.Component;

import com.hallo.fw.util.FWLogUtil;
import com.hallo.fw.util.FWString;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * JWT 签发与校验。
 *
 * <p>
 * 签名密钥从配置注入（application.yml 的 <code>hallo.jwt.secret</code>，可用环境变量
 * 
 * @author zhangxiaofeng
 * @create 2025年10月11日 13:58:50
 */
@Component
public class JwtUtil {
  /** token 有效期：application.yml 的 <code>hallo.jwt.expiration</code>，默认 7 天 */
  private final Duration expiration;

  /**
   * 登录态 cookie 名：与 Authorization 头携带同一个 JWT，专供 {@code /file/**} 下载路径使用
   * （浏览器给 {@code <img>} 发不出自定义头）。cookie 不随 URL 转移，链接被复制走时授权不跟着走。
   */
  public static final String TOKEN_COOKIE_NAME = "hallo_token";

  private final SecretKey key;

  public JwtUtil(@Value("${hallo.jwt.secret}") String secret,
      @Value("${hallo.jwt.expiration:7d}") Duration expiration) {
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
    this.expiration = expiration;
  }

  public String createToken(String uid) {
    return Jwts.builder()
        .setSubject(uid)
        .setExpiration(new Date(System.currentTimeMillis() + expiration.toMillis()))
        .signWith(key)
        .compact();
  }

  /**
   * 构建登录态 cookie：HttpOnly（前端不读，token 仍走 localStorage + Authorization 头）、
   * SameSite=Lax（跨站盗链不带 cookie）、有效期与 JWT 一致（无状态保持）。
   */
  public ResponseCookie tokenCookie(String token, boolean secure) {
    ResponseCookieBuilder builder = ResponseCookie.from(TOKEN_COOKIE_NAME, token)
        .httpOnly(true)
        .path("/")
        .sameSite("Lax")
        .maxAge(expiration);
    if (secure) {
      builder.secure(true);
    }
    return builder.build();
  }

  public Claims parseToken(String token) {
    return Jwts.parserBuilder()
        .setSigningKey(key)
        .build()
        .parseClaimsJws(token)
        .getBody();
  }
}
