package com.hallo.fw.config;

import org.springframework.stereotype.Component;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.shared.repository.SystemConfigRepository;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import com.hallo.fw.util.FWLogUtil;

@Component
@RequiredArgsConstructor
public class FileConfig {

    private final SystemConfigRepository systemConfigRepository;

    private String uploadDir;
    private long maxSize;
    private int retainDays;

    @PostConstruct
    public void init() {
        uploadDir = getDbConfig(SystemConfigKey.FILE_UPLOAD_DIR.getKey(), System.getProperty("user.home") + "/.hallo/files");
        maxSize = Long.parseLong(getDbConfig(SystemConfigKey.FILE_MAX_SIZE.getKey(), "104857600"));
        retainDays = Integer.parseInt(getDbConfig(SystemConfigKey.FILE_RETAIN_DAYS.getKey(), "180"));
        FWLogUtil.info(String.format("file initialization: uploadDir=%s, maxSize=%d, retainDays=%d", uploadDir, maxSize, retainDays));
    }

    private String getDbConfig(String key, String defaultValue) {
        try {
            var config = systemConfigRepository.getByKey(key);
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
    public String getUrlPrefix() { return "/file/"; }
}
