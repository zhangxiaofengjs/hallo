package com.hallo.fw.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.lang.NonNull;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.hallo.fw.config.interceptor.JwtInterceptor;
import com.hallo.fw.config.system.FileConfig;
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
        .excludePathPatterns("/api/login", "/api/register", "/api/register-allow", "/api/webhook/event/**");
  }

  @Override
  public void addResourceHandlers(@NonNull ResourceHandlerRegistry registry) {
    // 协商缓存：浏览器缓存图片但每次使用前向服务端验证文件是否仍存在
    // 文件存在 → 304 Not Modified（秒开）; 文件被清理 → 404（显示破图/下载提示）
    registry.addResourceHandler("/file/**")
        .addResourceLocations(FWPath.toResourceLocation(fileConfig.getUploadDir()))
        .setCacheControl(CacheControl.noCache().cachePublic());
  }
}