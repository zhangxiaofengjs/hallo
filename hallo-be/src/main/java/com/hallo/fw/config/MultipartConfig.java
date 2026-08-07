package com.hallo.fw.config;

import org.springframework.boot.web.servlet.MultipartConfigFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.unit.DataSize;

import jakarta.servlet.MultipartConfigElement;

/**
 * 容器层硬屏障：防止超大文件耗尽内存/线程。
 * 业务层实际限制由系统设定表 file.max-size 在 LocalFileStorageService 中校验。
 *
 * @author shenshijia
 */
@Configuration
public class MultipartConfig {

    /**
     * 硬上限 500MB，只拦截明显异常的请求，正常超限请求穿透到业务层返回中文提示。
     */
    private static final long HARD_MAX_SIZE_MB = 500;

    @Bean
    public MultipartConfigElement multipartConfigElement() {
        MultipartConfigFactory factory = new MultipartConfigFactory();
        DataSize maxSize = DataSize.ofMegabytes(HARD_MAX_SIZE_MB);
        factory.setMaxFileSize(maxSize);
        factory.setMaxRequestSize(maxSize);
        return factory.createMultipartConfig();
    }
}
