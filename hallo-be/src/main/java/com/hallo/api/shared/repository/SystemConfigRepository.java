package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.SystemConfigRepositoryMapper;
import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;
import com.hallo.api.shared.mapper.parameter.SystemConfigRepositoryParam;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class SystemConfigRepository {
  private final SystemConfigRepositoryMapper systemConfigRepositoryMapper;

  /**
   * 按配置键查询系统配置
   *
   * @param key
   * @return
   */
  public SystemConfigRepositoryModel getByKey(String key) {
    SystemConfigRepositoryParam param = new SystemConfigRepositoryParam();
    param.setKey(key);
    List<SystemConfigRepositoryModel> systemConfigs = systemConfigRepositoryMapper.getSystemConfigList(param);
    if (systemConfigs.size() == 1) {
      return systemConfigs.get(0);
    }
    return null;
  }

  /**
   * 按 ID 查询系统配置
   *
   * @param id
   * @return
   */
  public SystemConfigRepositoryModel getById(Long id) {
    SystemConfigRepositoryParam param = new SystemConfigRepositoryParam();
    param.setId(id);
    List<SystemConfigRepositoryModel> systemConfigs = systemConfigRepositoryMapper.getSystemConfigList(param);
    if (systemConfigs.size() == 1) {
      return systemConfigs.get(0);
    }
    return null;
  }

  /**
   * 查询所有系统配置
   *
   * @return
   */
  public List<SystemConfigRepositoryModel> getAll() {
    return systemConfigRepositoryMapper.getSystemConfigList(null);
  }

  /**
   * 更新系统配置
   *
   * @param model
   * @return
   */
  public int update(SystemConfigRepositoryModel model) {
    return systemConfigRepositoryMapper.update(model);
  }
}
