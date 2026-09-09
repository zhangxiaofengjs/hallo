package com.hallo.fw.config.system;

import org.springframework.stereotype.Component;

import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.shared.repository.SystemConfigRepository;

import lombok.RequiredArgsConstructor;

/**
 * AI 系统配置读取：集中从 t_system_config 读取 ai.* 键并给默认值。
 *
 * <p>
 * 缺行语义见设计文档 §4.3：enabled 默认为 false（离线静默）；base-url 为空视为失效；
 * 数值型缺省/非法/非正数时回落默认值。全部读取发生在机器人异步线程，不依赖登录上下文。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class AiConfig {

  private final SystemConfigRepository systemConfigRepository;

  /**
   * 是否启用：enabled=true 且 base-url 非空白
   */
  public boolean isEnabled() {
    return systemConfigRepository.getValue(SystemConfigKey.AI_ENABLED.getKey(), false) && !getBaseUrl().isBlank();
  }

  public String getBaseUrl() {
    return systemConfigRepository.getValue(SystemConfigKey.AI_BASE_URL.getKey(), "");
  }

  public String getApiKey() {
    return systemConfigRepository.getValue(SystemConfigKey.AI_API_KEY.getKey(), "");
  }

  public String getModel() {
    return systemConfigRepository.getValue(SystemConfigKey.AI_MODEL.getKey(), "llama3");
  }

  public String getSystemPrompt() {
    return systemConfigRepository.getValue(SystemConfigKey.AI_SYSTEM_PROMPT.getKey(), "");
  }

  public int getMaxContextMessages() {
    int value = systemConfigRepository.getValue(SystemConfigKey.AI_MAX_CONTEXT_MESSAGES.getKey(), 20);
    return value > 0 ? value : 20;
  }

  public long getTimeoutSeconds() {
    long value = systemConfigRepository.getValue(SystemConfigKey.AI_TIMEOUT_SECONDS.getKey(), 60L);
    return value > 0 ? value : 60L;
  }

  public String getTools() {
    return systemConfigRepository.getValue(SystemConfigKey.AI_TOOLS.getKey(), "[]");
  }

}
