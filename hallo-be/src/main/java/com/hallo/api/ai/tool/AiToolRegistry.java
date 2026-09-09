package com.hallo.api.ai.tool;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.fw.config.system.AiConfig;
import com.hallo.fw.util.FWLogUtil;

import lombok.Data;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * AI 工具注册中心：从 t_system_config 的 {@code ai.tools} 配置读取工具数组，
 * 动态创建 {@link AiToolCallback} 实例供 ChatClient 注册。
 *
 * <p>
 * 配置格式（t_system_config 表）：
 * <pre>{@code
 * [
 * {
 * "name": "query_attendance",
 * "description": "根据员工邮件地址和日期查询出勤记录",
 * "url": "http://58.221.227.150:1212/hsys/attendance",
 * "method": "POST",
 * "headers": {"hsys-auth-token": "xxxxx"},
 * "parameters": [
 * {"name": "email", "type": "string", "description": "员工邮件地址", "required":
 * true},
 * {"name": "date", "type": "string", "description": "日期，格式 YYYY-MM-DD",
 * "required": false}
 * ],
 * "requestBody": {"email": "${email}", "date": "${date}"},
 * "resultFields": ["name", "date", "start", "end"]
 * }
 * ]
 * }</pre>
 *
 * <p>
 * 新增工具只需修改 ai.tools 配置，重启或热更新后自动生效，无需改代码。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class AiToolRegistry {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final AiConfig aiConfig;

  @Getter
  private List<ToolCallback> tools = Collections.emptyList();

  /**
   * 刷新工具列表：从 ai.tools 配置解析所有工具并重建实例。
   * 在 ChatClient 缓存失效重建时由 AiChatClientFactory 调用。
   */
  public synchronized void refresh() {
    String rawTools = aiConfig.getTools();
    List<ToolCallback> newTools = new ArrayList<>();
    if (rawTools == null || rawTools.isBlank()) {
      tools = newTools;
      return;
    }
    try {
      List<ToolConfig> configs = MAPPER.readValue(rawTools, new TypeReference<List<ToolConfig>>() {
      });
      for (ToolConfig config : configs) {
        try {
          newTools.add(new AiToolCallback(config, aiConfig.getTimeoutSeconds()));
        } catch (Exception e) {
          FWLogUtil.error("AI 工具配置构建失败: " + config.getName() + " - " + e.getMessage());
        }
      }
    } catch (Exception e) {
      FWLogUtil.error("AI  工具配置解析失败: " + e.getMessage());
    }
    tools = newTools;
  }

  /**
   * 工具定义配置
   */
  @Data
  public static class ToolConfig {
    private String name;
    private String description;
    private String url;
    private String method = "POST";
    private Map<String, String> headers;
    private Map<String, Object> requestBody;
    private List<String> resultFields;
    private List<ParamConfig> parameters;
  }

  /**
   * 工具参数声明：用于生成 LLM 可见的 JSON Schema，以及校验必填参数。
   */
  @Data
  public static class ParamConfig {
    private String name;
    private String type = "string";
    private String description = "";
    private boolean required = true;
  }
}

// 数据库配置：修改 t_system_config 的 ai.tools 值为 JSON 数组即新增/修改工具。

// INSERT INTO t_system_config (config_key, config_value) VALUES
// ('ai.tools', '[
// {
// "name": "query_attendance",
// "description": "根据员工邮件地址和日期查询出勤记录",
// "url": "http://58.221.227.150:1212/hsys/attendance",
// "method": "POST",
// "headers": {"hsys-auth-token": "xxxxx"},
// "parameters": [
// {"name": "email", "type": "string", "description": "员工邮件地址", "required":
// true},
// {"name": "date", "type": "string", "description": "日期，格式 YYYY-MM-DD",
// "required": false}
// ],
// "requestBody": {"email": "${email}", "date": "${date}"},
// "resultFields": ["姓名", "日期", "出勤时间", "退勤时间"]
// }
// ]');
