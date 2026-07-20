package com.hallo.fw.config;

import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;
import com.hallo.api.shared.repository.SystemConfigRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import com.hallo.fw.util.FWLogUtil;

@Component
@RequiredArgsConstructor
public class FileConfig {

    private final SystemConfigRepository systemConfigRepository;

    @Value("${hallo.file.url-prefix:/file/}")
    private String urlPrefix;

    private String uploadDir;
    private long maxSize;
    private int retainDays;

    @PostConstruct
    public void init() {
        uploadDir = getDbConfig("file.upload-dir", System.getProperty("user.home") + "/.hallo/files");
        maxSize = Long.parseLong(getDbConfig("file.max-size", "104857600"));
        retainDays = Integer.parseInt(getDbConfig("file.retain-days", "180"));
        FWLogUtil.info(String.format("file initialization: uploadDir=%s, maxSize=%d, retainDays=%d, urlPrefix=%s", uploadDir, maxSize, retainDays, urlPrefix));
    }

    private String getDbConfig(String key, String defaultValue) {
        try {
            var config = systemConfigRepository.findByKey(key);
            if (config != null && config.getValue() != null) {
                return config.getValue();
            }
        } catch (Exception e) {
            FWLogUtil.error(String.format("configs get failed from DB key=%s", key));
            FWLogUtil.error(e);
        }
        return defaultValue;
    }

    public String getUploadDir() { return uploadDir; }
    public long getMaxSize() { return maxSize; }
    public int getRetainDays() { return retainDays; }
    public String getUrlPrefix() { return urlPrefix; }
}
