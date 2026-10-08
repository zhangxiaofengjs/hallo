package com.hallo.fw.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.hallo.fw.config.interceptor.FileAuthInterceptor;
import com.hallo.fw.config.interceptor.JwtInterceptor;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {
  private final JwtInterceptor jwtInterceptor;
  private final FileAuthInterceptor fileAuthInterceptor;

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(jwtInterceptor)
        .addPathPatterns("/api/**")
        .excludePathPatterns("/api/login", "/api/register", "/api/register-allow", "/api/webhook/event/**");
    // 文件下载：子资源请求发不出 Authorization 头，改验登录态 cookie
    registry.addInterceptor(fileAuthInterceptor)
        .addPathPatterns("/file/**");
  }
}