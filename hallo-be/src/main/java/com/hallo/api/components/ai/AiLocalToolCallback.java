package com.hallo.api.components.ai;

import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.fw.util.FWLogUtil;

import lombok.Getter;

/**
 * 本地工具回调：ai.tools 里声明了 {@code handler} 的工具不走 HTTP，转交给对应的
 * {@link AiLocalTool} 实现执行。工具定义（名称/描述/入参 schema）仍由配置生成。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public class AiLocalToolCallback implements ToolCallback {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
  };

  @Getter
  private final ToolDefinition toolDefinition;

  private final AiLocalTool localTool;
  private final List<AiToolRegistry.ParamConfig> parameters;
  private final AiToolParams aiToolParams;

  public AiLocalToolCallback(AiToolRegistry.ToolConfig config, AiLocalTool localTool,
      AiToolParams aiToolParams) {
    this.localTool = localTool;
    this.aiToolParams = aiToolParams;
    this.parameters = config.getParameters() != null ? config.getParameters() : List.of();
    this.toolDefinition = DefaultToolDefinition.builder()
        .name(config.getName())
        .description(config.getDescription())
        .inputSchema(AiToolSchema.build(config.getParameters()))
        .build();
  }

  @Override
  public String call(String toolInput) {
    return call(toolInput, new ToolContext(Map.of()));
  }

  @Override
  public String call(String toolInput, ToolContext toolContext) {
    Map<String, Object> context = toolContext == null || toolContext.getContext() == null
        ? Map.of()
        : toolContext.getContext();
    try {
      Map<String, Object> input = toolInput == null || toolInput.isBlank()
          ? Map.of()
          : MAPPER.readValue(toolInput, MAP_TYPE);
      return localTool.call(aiToolParams.applyDefaults(parameters, input, context), context);
    } catch (Exception e) {
      FWLogUtil.warn("本地工具 " + toolDefinition.name() + " 调用失败: " + e.getMessage());
      return "工具调用失败，请稍后再试。";
    }
  }
}
