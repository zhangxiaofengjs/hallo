package com.hallo.api.system.config.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.system.config.dto.request.SystemConfigRequest;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class SystemConfigService {

  private final SystemConfigRepository systemConfigRepository;

  /**
   * 获取所有系统配置项
   * 
   * @return
   */
  public List<SystemConfigRepositoryModel> getAll() {
    return systemConfigRepository.getAll();
  }

  /**
   * 更新配置项
   * 
   * @param response
   */
  public void update(SystemConfigRequest request) {
    if (request.getValue() == null || request.getValue().trim().isEmpty()) {
      BizException.throwException("配置值不能为空");
    }

    // 校验配置项是否存在
    SystemConfigRepositoryModel existing = systemConfigRepository.getById(request.getId());
    if (existing == null) {
      BizException.throwException("配置项不存在");
    }

    SystemConfigRepositoryModel model = new SystemConfigRepositoryModel();
    model.setId(request.getId());
    model.setValue(request.getValue().trim());
    model.setUpdatedUserId(SecurityContext.getLoginUserId());
    systemConfigRepository.update(model);
  }

}
