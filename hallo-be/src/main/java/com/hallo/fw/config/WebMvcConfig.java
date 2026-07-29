package com.hallo.fw.config;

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

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(jwtInterceptor)
        .addPathPatterns("/api/**")
        .excludePathPatterns("/api/login");
  }

  @Override
  public void addResourceHandlers(@NonNull ResourceHandlerRegistry registry) {
      // 文件静态资源映射
      registry.addResourceHandler("/file/**")
              .addResourceLocations(FWPath.toResourceLocation(fileConfig.getUploadDir()));
  }
}