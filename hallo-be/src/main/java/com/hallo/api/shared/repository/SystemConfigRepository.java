package com.hallo.api.shared.repository;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.SystemConfigRepositoryMapper;
import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SystemConfigRepository {
  private final SystemConfigRepositoryMapper systemConfigMapper;

  /**
   * 按配置键查询系统配置
   *
   * @param key
   * @return
   */
  public SystemConfigRepositoryModel getByKey(String key) {
    return systemConfigMapper.getByKey(key);
  }
}
