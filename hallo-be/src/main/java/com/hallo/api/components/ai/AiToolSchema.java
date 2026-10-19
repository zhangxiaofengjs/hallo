package com.hallo.api.components.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.fw.util.FWLogUtil;

/**
 * AI 工具入参 JSON Schema 生成：HTTP 工具（{@link AiHttpToolCallback}）与本地工具
 * （{@link AiLocalToolCallback}）共用，保证同一份 ai.tools 参数声明生成一致的 schema。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public final class AiToolSchema {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  /** 生成失败时的兜底 schema：无参对象 */
  private static final String EMPTY_SCHEMA = "{ \"type\": \"object\", \"properties\": {}, \"required\": [] }";

  private AiToolSchema() {
  }

  /** 按参数声明生成 LLM 可见的 JSON Schema；未声明参数即无参工具。 */
  public static String build(List<AiToolRegistry.ParamConfig> parameters) {
    List<AiToolRegistry.ParamConfig> params = parameters == null ? List.of() : parameters;
    try {
      Map<String, Object> properties = new LinkedHashMap<>();
      List<String> required = new ArrayList<>();
      for (AiToolRegistry.ParamConfig p : params) {
        Map<String, Object> property = new LinkedHashMap<>();
        property.put("type", p.getType() == null ? "string" : p.getType());
        property.put("description", p.getDescription() == null ? "" : p.getDescription());
        // 字面量默认值如实写进 schema；${...} 占位符随时间/上下文变化，不写
        if (p.getDefaultValue() != null && !AiToolParams.isPlaceholder(p.getDefaultValue())) {
          property.put("default", p.getDefaultValue());
        }
        properties.put(p.getName(), property);
        if (p.isRequired()) {
          required.add(p.getName());
        }
      }
      Map<String, Object> schema = new LinkedHashMap<>();
      schema.put("type", "object");
      schema.put("properties", properties);
      schema.put("required", required);
      return MAPPER.writeValueAsString(schema);
    } catch (Exception e) {
      FWLogUtil.warn("工具参数 schema 生成失败: " + e.getMessage());
      return EMPTY_SCHEMA;
    }
  }
}
