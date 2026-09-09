package com.hallo.api.ai.tool;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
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
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.fw.util.FWLogUtil;

import lombok.Getter;

/**
 * 通用 API 工具回调：根据 SystemConfig 中的 ai.tools 配置动态执行 HTTP API 调用。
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
 * {@code ${__userMail}}（触发用户邮箱）、{@code ${__today}}/昨天/明天/{@code
 * ${__date+N}}（默认日期），
 * 具体见 {@link #resolveField(String, Object, Map)}。
 *
 * @author zhangxiaofeng
 */
public class AiToolCallback implements ToolCallback {

  /** 工具上下文：触发用户邮箱 */
  public static final String CTX_USER_MAIL = "_TOOL_CONTEXT_userMail";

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
  private final RestClient restClient;

  public AiToolCallback(AiToolRegistry.ToolConfig config, long timeoutSeconds) {
    this.parameters = config.getParameters() != null ? config.getParameters() : List.of();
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

    SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
    long normalizedTimeoutSeconds = timeoutSeconds > 0 ? timeoutSeconds : 60L;
    long timeoutMs = Math.min(normalizedTimeoutSeconds * 1000L, Integer.MAX_VALUE);
    requestFactory.setConnectTimeout((int) timeoutMs);
    requestFactory.setReadTimeout((int) timeoutMs);
    this.restClient = RestClient.builder()
        .requestFactory(requestFactory)
        .baseUrl(apiUrl)
        .build();
  }

  /**
   * 动态生成 LLM 可见的 JSON Schema：无参数时给一个默认 string 参数；
   * 有 parameters 声明时按声明生成各自类型与必填属性。
   */
  private String buildInputSchema() {
    try {
      Map<String, Object> properties = new LinkedHashMap<>();
      List<String> required = new ArrayList<>();
      if (parameters.isEmpty()) {
        properties.put("keyword", Map.of(
            "type", "string",
            "description", "搜索关键词"));
        required.add("keyword");
      } else {
        for (AiToolRegistry.ParamConfig p : parameters) {
          properties.put(p.getName(), Map.of(
              "type", p.getType() == null ? "string" : p.getType(),
              "description", p.getDescription() == null ? "" : p.getDescription()));
          if (p.isRequired()) {
            required.add(p.getName());
          }
        }
      }
      Map<String, Object> schema = new LinkedHashMap<>();
      schema.put("type", "object");
      schema.put("properties", properties);
      schema.put("required", required);
      return MAPPER.writeValueAsString(schema);
    } catch (Exception e) {
      FWLogUtil.warn("工具参数 schema 生成失败: " + e.getMessage());
      return "{ \"type\": \"object\", \"properties\": { \"keyword\": { \"type\": \"string\" } }, \"required\": [\"keyword\"] }";
    }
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
      Map<String, Object> input = MAPPER.readValue(toolInput, MAP_TYPE);
      Map<String, Object> body = resolveBody(input, ctx);
      String queryLabel = buildQueryLabel(input);

      RestClient client = restClient;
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
   * 解析出用于错误提示的查询关键词（取第一个字符串参数的原始值）。
   */
  private String buildQueryLabel(Map<String, Object> input) {
    for (AiToolRegistry.ParamConfig p : parameters) {
      Object v = input.get(p.getName());
      if (v != null) {
        return String.valueOf(v);
      }
    }
    if (input.containsKey("keyword")) {
      return String.valueOf(input.get("keyword"));
    }
    return "";
  }

  private Map<String, Object> resolveBody(Map<String, Object> input, Map<String, Object> ctx) {
    if (requestBody == null) {
      Map<String, Object> fallback = new LinkedHashMap<>();
      for (AiToolRegistry.ParamConfig p : parameters) {
        fallback.put(p.getName(), input.getOrDefault(p.getName(), ""));
      }
      if (fallback.isEmpty()) {
        fallback.put("keyword", input.getOrDefault("keyword", ""));
      }
      return fallback;
    }
    Map<String, Object> resolved = new LinkedHashMap<>();
    requestBody.forEach((key, value) -> resolved.put(key, resolveField(key, value, input, ctx)));
    return resolved;
  }

  /**
   * 解析 requestBody 单个字段。支持保留占位符（以 __ 开头）：
   * <ul>
   * <li>{@code ${__CURRENT_USER_MAIL__}} — 恒定取触发用户邮箱</li>
   * <li>{@code ${__DEFAULT_TODAY__}} — 未设定的日期取今天</li>
   * <li>{@code ${__TODAY__}} — 今天日期</li>
   * </ul>
   * 其余占位符按 LLM 参数解析（缺失时保留原占位符）。
   */
  private Object resolveField(String key, Object value, Map<String, Object> input, Map<String, Object> ctx) {
    if (value instanceof String s && s.startsWith("${") && s.endsWith("}")) {
      String varName = s.substring(2, s.length() - 1);

      // 处理系统支持的参数
      switch (varName) {
        case "__CURRENT_USER_MAIL__":
          Object mail = ctx.get(CTX_USER_MAIL);
          return mail == null ? "" : String.valueOf(mail);
        case "__DEFAULT_TODAY__":
          Object llmDate = input.get(key);
          if (llmDate != null && !String.valueOf(llmDate).isBlank() &&
              String.valueOf(llmDate).matches("\\d{4}-\\d{2}-\\d{2}")) {
            // 如果大模型找到日期就返回
            return llmDate;
          }
          return LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
        case "__TODAY__":
          return LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
      }
    }

    return resolvePlaceholder(value, input);
  }

  private Object resolvePlaceholder(Object value, Map<String, Object> input) {
    if (value instanceof String s && s.startsWith("${") && s.endsWith("}")) {
      String varName = s.substring(2, s.length() - 1);
      if (input.containsKey(varName)) {
        return input.get(varName);
      }
      if (isOptionalParameter(varName)) {
        return "";
      }
      return s;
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

  private boolean isOptionalParameter(String name) {
    for (AiToolRegistry.ParamConfig parameter : parameters) {
      if (name.equals(parameter.getName()) && !parameter.isRequired()) {
        return true;
      }
    }
    return false;
  }

  @SuppressWarnings("unchecked")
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
