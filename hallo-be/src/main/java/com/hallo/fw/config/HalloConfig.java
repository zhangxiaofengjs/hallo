package com.hallo.fw.config;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.stereotype.Component;

import com.hallo.fw.exception.BizException;

import lombok.Data;

@ConfigurationProperties(prefix = "hallo.avatar")
@Data
@Component
public class HalloConfig {
    private String uploadDir;
    private String uploadPrefix;
    private String defaultDir;
    private long maxSize = 2097152L;

    public String getUploadAvatarsDir() {
        // 如果未配置，动态构建默认值
        return uploadDir != null ? uploadDir : System.getProperty("user.home") + "/.hallo/avatars";
    }

    public String getUploadAvatarsUrlPrefix() {
        return uploadPrefix != null ? uploadPrefix : "/hallo/user-avatars/";
    }

    public String getDefaultDir() {
        // 如果未配置，动态构建默认值
        return defaultDir != null ? defaultDir : "avatars/";
    }

    public String getDefaultAvatarUrlPrefix() {
        String dir = defaultDir != null ? defaultDir : "avatars/";
        if (!dir.endsWith("/")) {
            dir += "/";
        }
        return "/hallo/static/" + dir;
    }

    /**
     * 获取默认头像的 classpath 扫描路径（如 classpath:/static/avatars/*）
     */
    public String getDefaultAvatarLocationPattern() {
        String dir = getDefaultDir();
        if (!dir.endsWith("/")) {
            dir += "/";
        }
        return "classpath:/static/" + dir + "*";
    }

    /**
     * 扫描 classpath 获取所有默认头像的完整 URL 列表
     */
    public List<String> getDefaultAvatars() {
        List<String> avatars = new ArrayList<>();
        String urlPrefix = getDefaultAvatarUrlPrefix();
        String locationPattern = getDefaultAvatarLocationPattern();
        try {
            ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
            Resource[] resources = resolver.getResources(locationPattern);
            for (Resource resource : resources) {
                String filename = resource.getFilename();
                if (filename != null) {
                    avatars.add(urlPrefix + filename);
                }
            }
        } catch (IOException e) {
            BizException.throwException("获取文件失败：" + e.getMessage());     
        }
        return avatars;
    }
}
