package com.hallo.api.system.config.service;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.hallo.api.common.enums.SystemConfigCategory;
import com.hallo.api.common.enums.SystemConfigKey;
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
   * 获取按分类分组的配置项列表
   *
   * @return
   */
  public List<TabInfo> getGroupedAll() {
    List<SystemConfigRepositoryModel> all = systemConfigRepository.getAll();
    Map<String, SystemConfigRepositoryModel> configByKey = all.stream()
        .collect(Collectors.toMap(SystemConfigRepositoryModel::getKey, Function.identity()));

    return Arrays.stream(SystemConfigCategory.values())
        .map(cat -> new TabInfo(
            cat.getCode(),
            cat.getValue(),
            List.of(new CardInfo(
                cat.getValue(),
                cat.getKeys().stream()
                    .map(configKey -> toItem(configKey, configByKey.get(configKey.getKey())))
                    .filter(v -> v != null)
                    .toList()))))
        .toList();
  }

  private ItemInfo toItem(SystemConfigKey configKey, SystemConfigRepositoryModel cfg) {
    if (cfg == null) {
      return null;
    }
    return new ItemInfo(cfg.getId(), cfg.getKey(), cfg.getValue(),
        configKey.getComment(), configKey.getEditType());
  }

  private record TabInfo(String tabKey, String tabTitle, List<CardInfo> cards) {
  }

  private record CardInfo(String title, List<ItemInfo> items) {
  }

  private record ItemInfo(Long id, String key, String value, String comment, String editType) {
  }

  /**
   * 更新配置项
   *
   * @param request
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

    String value = request.getValue().trim();

    // 校验值格式
    SystemConfigKey configKey = SystemConfigKey.of(existing.getKey());
    if (configKey != null) {
      validateValue(configKey.getEditType(), value);
    }

    SystemConfigRepositoryModel model = new SystemConfigRepositoryModel();
    model.setId(request.getId());
    model.setValue(value);
    model.setUpdatedUserId(SecurityContext.getLoginUserId());
    systemConfigRepository.update(model);
  }

  private void validateValue(String editType, String value) {
    if (SystemConfigKey.EDIT_TYPE_BOOLEAN.equals(editType)) {
      if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
        BizException.throwException("配置值必须为 true 或 false");
      }
    } else if (SystemConfigKey.EDIT_TYPE_INTEGER.equals(editType)) {
      if (!value.matches("\\d+")) {
        BizException.throwException("配置值必须为整数");
      }
    } else if (SystemConfigKey.EDIT_TYPE_NUMBER.equals(editType)) {
      if (!value.matches("\\d+(\\.\\d+)?")) {
        BizException.throwException("配置值必须为数字");
      }
    } else if (SystemConfigKey.EDIT_TYPE_PATH.equals(editType)) {
      if (!value.matches("^([a-zA-Z]:/|//|/)(?:[^/:]+(?:/[^/:]+)*)?$")
          || value.matches(".*[\\\\<>\"|?*].*")) {
        BizException.throwException("配置值必须为有效的路径");
      }
    }
  }

}
