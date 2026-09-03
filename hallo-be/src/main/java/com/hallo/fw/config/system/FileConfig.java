package com.hallo.fw.config.system;

import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.fw.util.FWLogUtil;

import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class FileConfig {

  private final SystemConfigRepository systemConfigRepository;

  private String uploadDir;
  private long maxSize;
  private int retainDays;

  @PostConstruct
  public void init() {
    uploadDir = systemConfigRepository.getValue(SystemConfigKey.FILE_UPLOAD_DIR.getKey(),
        System.getProperty("user.home") + "/.hallo/files");
    maxSize = systemConfigRepository.getValue(SystemConfigKey.FILE_MAX_SIZE.getKey(), 104857600L);
    retainDays = systemConfigRepository.getValue(SystemConfigKey.FILE_RETAIN_DAYS.getKey(), 180);
    FWLogUtil.info(
        String.format("file initialization: uploadDir=%s, maxSize=%d, retainDays=%d", uploadDir, maxSize, retainDays));
  }

  public String getUploadDir() {
    return uploadDir;
  }

  public long getMaxSize() {
    return maxSize;
  }

  public int getRetainDays() {
    return retainDays;
  }

  public String getUrlPrefix() {
    return "/file/";
  }
}
