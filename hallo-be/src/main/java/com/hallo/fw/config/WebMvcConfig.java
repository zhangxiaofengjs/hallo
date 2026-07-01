package com.hallo.fw.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.hallo.fw.config.interceptor.JwtInterceptor;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {
  // @Override 全局的CORS配置，允许所有路径的跨域请求
  // public void addCorsMappings(CorsRegistry registry) {
  // registry.addMapping("/**").allowedOrigins("*");
  // }
  private final JwtInterceptor jwtInterceptor;

  @Value("${hallo.avatar.upload-dir:${user.home}/.hallo/avatars}")
  private String avatarUploadDir;

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(jwtInterceptor)
        .addPathPatterns("/api/**")
        .excludePathPatterns("/api/login");
  }

  @Override
  public void addResourceHandlers(@NonNull ResourceHandlerRegistry registry) {
      registry.addResourceHandler("/static/**")
              .addResourceLocations("classpath:/static/")
              .setCachePeriod(2592000); // 30天缓存
      
      String uploadLocation = "file:" + avatarUploadDir.replace("\\", "/");
      if (!uploadLocation.endsWith("/")) {
        uploadLocation += "/";
      }
      registry.addResourceHandler("/user-avatars/**")
              .addResourceLocations(uploadLocation);
  }
}