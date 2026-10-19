package com.hallo.api.components.ai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.tool.ToolCallback;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.fw.config.system.AiConfig;
import com.hallo.fw.util.FWLogUtil;

import lombok.Data;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * AI 工具注册中心：从 t_system_config 的 {@code ai.tools} 配置读取工具数组，
 * 动态创建 {@link AiHttpToolCallback} 实例供 ChatClient 注册。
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
 * "default": "${__NOW__}", "required": false}
 * ],
 * "requestBody": {"email": "${email}", "date": "${date}"},
 * "resultFields": ["name", "date", "start", "end"]
 * }
 * ]
 * }</pre>
 *
 * <p>
 * 新增工具只需修改 ai.tools 配置，重启或热更新后自动生效，无需改代码。
 * 声明了 {@code handler} 的工具不走 HTTP，交给对应的 {@link AiLocalTool} 实现执行。
 *
 * @author zhangxiaofeng
 */
@Component
@RequiredArgsConstructor
public class AiToolRegistry {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final AiConfig aiConfig;
  private final List<AiLocalTool> localTools;
  private final AiToolParams aiToolParams;

  @Getter
  private List<ToolCallback> tools = Collections.emptyList();

  /**
   * 刷新工具列表：从 ai.tools 配置解析所有工具并重建实例。
   * 在 ChatClient 缓存失效重建时由 AiChatClientFactory 调用。
   *
   * <p>每个工具都套一层 {@link SpaceAwareToolCallback}：工具回调由 Spring AI 调度到
   * Reactor 线程执行，执行前需要回放触发消息所在的空间（见该类说明）。
   */
  public synchronized void refresh() {
    String rawTools = aiConfig.getTools();
    List<ToolCallback> newTools = new ArrayList<>();
    if (rawTools == null || rawTools.isBlank()) {
      tools = newTools;
      return;
    }
    Map<String, AiLocalTool> localToolMap = new LinkedHashMap<>();
    for (AiLocalTool localTool : localTools) {
      if (localTool.name() != null && !localTool.name().isBlank()) {
        localToolMap.put(localTool.name(), localTool);
      }
    }
    try {
      List<ToolConfig> configs = MAPPER.readValue(rawTools, new TypeReference<List<ToolConfig>>() {
      });
      for (ToolConfig config : configs) {
        try {
          if (config.getHandler() != null && !config.getHandler().isBlank()) {
            AiLocalTool localTool = localToolMap.get(config.getHandler());
            if (localTool == null) {
              FWLogUtil.error("AI 本地工具未找到: " + config.getHandler() + "（工具 " + config.getName() + "）");
              continue;
            }
            newTools.add(new SpaceAwareToolCallback(
                new AiLocalToolCallback(config, localTool, aiToolParams)));
          } else {
            newTools.add(new SpaceAwareToolCallback(new AiHttpToolCallback(config, aiToolParams)));
          }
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
    /** 本地工具标识：非空时交给对应的 AiLocalTool 执行，忽略 url */
    private String handler;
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
    /**
     * 默认值：模型没给（或给了空串）时顶上。可以是字面量，也可以是保留占位符
     * （{@code ${__NOW__}}、{@code ${__CURRENT_USER_MAIL__}}），由服务端解析。
     * 字面量会写进给模型看的 schema，占位符不会（值随时间/上下文变，写了会误导模型）。
     */
    @JsonProperty("default")
    private Object defaultValue;
    private boolean required = true;
  }
}
