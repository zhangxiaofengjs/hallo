package com.hallo.fw.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.hallo.fw.config.interceptor.JwtInterceptor;
import com.hallo.fw.util.FWPath;

import lombok.RequiredArgsConstructor;

@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {
  private final JwtInterceptor jwtInterceptor;

  private final FileConfig fileConfig;

  @Value("${hallo.avatar.upload-dir:${user.home}/.hallo/avatars}")
  private String avatarUploadDir;

  @Value("${hallo.file.url-prefix:/file/}")
  private String fileUrlPrefix;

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

      registry.addResourceHandler("/user-avatars/**")
              .addResourceLocations(FWPath.toResourceLocation(avatarUploadDir));

      // 文件静态资源映射，url-prefix 由 YAML 统一管理
      registry.addResourceHandler(FWPath.toResourcePattern(fileUrlPrefix))
              .addResourceLocations(FWPath.toResourceLocation(fileConfig.getUploadDir()));
  }
}