package com.hallo.api.components.ai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.DefaultToolDefinition;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.fw.util.FWLogUtil;

import lombok.Getter;

/**
 * HTTP 工具回调：根据 SystemConfig 中的 ai.tools 配置动态执行 HTTP API 调用；
 * 声明了 {@code handler} 的工具改由 {@link AiLocalToolCallback} 执行。
 *
 * <p>{@code ai.tools} 配置值为 JSON 数组，每个元素对应一个工具：
 * <pre>{@code
 * {
 * "name": "query_attendance",
 * "description": "根据邮件地址和日期查询出勤记录",
 * "url": "http://example.com/api/attendance",
 * "method": "POST",
 * "headers": {"hsys-auth-token": "xxxxx"},
 * "parameters": [
 * {"name": "email", "type": "string", "description": "员工邮件地址", "required":
 * true},
 * {"name": "date", "type": "string", "description": "日期，格式 YYYY-MM-DD",
 * "required": true}
 * ],
 * "requestBody": {"email": "${email}", "date": "${date}"},
 * "resultFields": ["name", "data", "start", "end"]
 * }
 * }</pre>
 *
 * <p>LLM 调用时传入 JSON 参数，requestBody 中的 {@code ${param}} 占位符从 LLM 参数中提取。
 * 另有保留占位符（以 {@code __} 开头）由服务端解析：
 * {@code ${__CURRENT_USER_MAIL__}}（触发用户邮箱）、{@code ${__NOW__}}（今天日期），
 * 见 {@link AiToolParams#resolveReserved}。参数声明里的 {@code default} 会先补上
 * 模型没给的值，再解析 requestBody。
 *
 * @author zhangxiaofeng
 */
public class AiHttpToolCallback implements ToolCallback {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
  };

  @Getter
  private final ToolDefinition toolDefinition;

  private final String apiUrl;
  private final String method;
  private final Map<String, String> headers;
  private final Map<String, Object> requestBody;
  private final List<String> resultFields;
  private final List<AiToolRegistry.ParamConfig> parameters;
  private final AiToolParams aiToolParams;

  public AiHttpToolCallback(AiToolRegistry.ToolConfig config, AiToolParams aiToolParams) {
    this.parameters = config.getParameters() != null ? config.getParameters() : List.of();
    this.aiToolParams = aiToolParams;
    this.toolDefinition = DefaultToolDefinition.builder()
        .name(config.getName())
        .description(config.getDescription())
        .inputSchema(buildInputSchema())
        .build();
    this.apiUrl = config.getUrl() != null && !config.getUrl().isBlank() ? config.getUrl() : "";
    this.method = config.getMethod() != null ? config.getMethod().toUpperCase() : "POST";
    this.headers = config.getHeaders() != null ? config.getHeaders() : Map.of();
    this.requestBody = config.getRequestBody();
    this.resultFields = config.getResultFields();
  }

  /**
   * 按参数声明生成 LLM 可见的 JSON Schema：参数类型/描述/必填，字面量默认值也一并给出。
   */
  private String buildInputSchema() {
    return AiToolSchema.build(parameters);
  }

  @Override
  public String call(String toolInput) {
    return call(toolInput, new ToolContext(Map.of()));
  }

  @Override
  public String call(String toolInput, ToolContext toolContext) {
    Map<String, Object> ctx = toolContext == null || toolContext.getContext() == null
        ? Map.of()
        : toolContext.getContext();
    try {
      Map<String, Object> input = aiToolParams.applyDefaults(parameters,
          MAPPER.readValue(toolInput, MAP_TYPE), ctx);
      Map<String, Object> body = resolveBody(input, ctx);
      String queryLabel = buildQueryLabel(input);

      RestClient client = RestClient.builder().baseUrl(apiUrl).build();
      HttpMethod httpMethod = HttpMethod.valueOf(method);
      Object response;
      if (headers.isEmpty()) {
        response = client.method(httpMethod)
            .contentType(MediaType.APPLICATION_JSON)
            .body(body)
            .retrieve()
            .body(Object.class);
      } else {
        response = client.method(httpMethod)
            .contentType(MediaType.APPLICATION_JSON)
            .headers(h -> headers.forEach(h::set))
            .body(body)
            .retrieve()
            .body(Object.class);
      }

      return formatResult(response, queryLabel, input);
    } catch (Exception e) {
      FWLogUtil.warn("工具 " + toolDefinition.name() + " 调用失败: " + e.getMessage());
      return "工具调用失败，请稍后再试。";
    }
  }

  /**
   * 解析出用于错误提示的查询关键词（取第一个有值的声明参数的原始值）。
   */
  private String buildQueryLabel(Map<String, Object> input) {
    for (AiToolRegistry.ParamConfig p : parameters) {
      Object v = input.get(p.getName());
      if (v != null) {
        return String.valueOf(v);
      }
    }
    return "";
  }

  private Map<String, Object> resolveBody(Map<String, Object> input, Map<String, Object> ctx) {
    if (requestBody == null) {
      Map<String, Object> fallback = new LinkedHashMap<>();
      for (AiToolRegistry.ParamConfig p : parameters) {
        fallback.put(p.getName(), input.getOrDefault(p.getName(), ""));
      }
      return fallback;
    }
    Map<String, Object> resolved = new LinkedHashMap<>();

    // 解析AI设定的tool所需要的参数
    requestBody.forEach((key, value) -> resolved.put(key, resolveField(value, input, ctx)));
    return resolved;
  }

  /**
   * 解析 requestBody 单个字段。保留占位符（{@code ${__CURRENT_USER_MAIL__}}、
   * {@code ${__NOW__}}）由服务端解析；其余占位符按模型参数解析（缺失时保留原占位符）。
   */
  private Object resolveField(Object value, Map<String, Object> input, Map<String, Object> ctx) {
    if (value instanceof String s && s.startsWith("${") && s.endsWith("}")) {
      String varName = s.substring(2, s.length() - 1);
      if (AiToolParams.isReserved(varName)) {
        return aiToolParams.resolveReserved(varName, ctx);
      }
    }

    return resolvePlaceholder(value, input);
  }

  private Object resolvePlaceholder(Object value, Map<String, Object> input) {
    if (value instanceof String s && s.startsWith("${") && s.endsWith("}")) {
      String varName = s.substring(2, s.length() - 1);
      return input.getOrDefault(varName, s);
    }
    if (value instanceof Map<?, ?> map) {
      Map<String, Object> resolvedMap = new LinkedHashMap<>();
      map.forEach((k, v) -> resolvedMap.put(String.valueOf(k), resolvePlaceholder(v, input)));
      return resolvedMap;
    }
    if (value instanceof List<?> list) {
      List<Object> resolvedList = new ArrayList<>();
      for (Object item : list) {
        resolvedList.add(resolvePlaceholder(item, input));
      }
      return resolvedList;
    }
    return value;
  }

  private String formatResult(Object response, String queryLabel, Map<String, Object> input) {
    if (response == null) {
      return "未找到与 \"" + queryLabel + "\" 匹配的信息。";
    }

    List<Map<String, Object>> rows;
    if (response instanceof List<?> list) {
      rows = (List<Map<String, Object>>) (List<?>) list;
    } else if (response instanceof Map<?, ?> map) {
      Object data = map.get("data");
      if (data instanceof List<?> list) {
        rows = (List<Map<String, Object>>) (List<?>) list;
      } else {
        try {
          return MAPPER.writeValueAsString(response);
        } catch (Exception e) {
          FWLogUtil.warn("工具结果序列化失败: " + e.getMessage());
          return String.valueOf(response);
        }
      }
    } else {
      return String.valueOf(response);
    }

    if (rows.isEmpty()) {
      return "未找到与 \"" + queryLabel + "\" 匹配的信息。";
    }

    StringBuilder sb = new StringBuilder();
    sb.append("查询到以下结果：\n\n");
    for (Map<String, Object> row : rows) {
      if (resultFields != null && !resultFields.isEmpty()) {
        for (int i = 0; i < resultFields.size(); i++) {
          if (i > 0)
            sb.append("，");
          sb.append(resultFields.get(i)).append(": ").append(row.getOrDefault(resultFields.get(i), "-"));
        }
      } else {
        int idx = 0;
        for (Map.Entry<String, Object> e : row.entrySet()) {
          if (idx++ > 0)
            sb.append("，");
          sb.append(e.getKey()).append(": ").append(e.getValue());
        }
      }
      sb.setLength(sb.length() - 1);
      sb.append("\n");
    }
    return sb.toString();
  }
}
