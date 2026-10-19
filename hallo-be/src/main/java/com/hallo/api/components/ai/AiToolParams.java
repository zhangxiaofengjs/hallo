package com.hallo.api.components.ai;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.hallo.api.common.dto.User;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * AI 工具参数补缺：模型没给（或给了空串）的声明参数，用参数自己的 {@code default} 顶上。
 *
 * <p>
 * {@code default} 可以是字面量，也可以是保留占位符（{@code ${__NOW__}}、
 * {@code ${__CURRENT_USER_MAIL__}}），由服务端解析。HTTP 工具与本地工具共用。
 *
 * @author zhangxiaofeng
 * @create 2026年10月19日
 */
@Component
@RequiredArgsConstructor
public class AiToolParams {

  private final UserCache userCache;

  /** 是否是 {@code ${...}} 占位符（值由服务端或其它参数决定，不是字面量） */
  public static boolean isPlaceholder(Object value) {
    return value instanceof String s && s.startsWith("${") && s.endsWith("}");
  }

  /** 是否是服务端解析的保留占位符（不来自模型参数） */
  public static boolean isReserved(String name) {
    return "__CURRENT_USER_MAIL__".equals(name) || "__NOW__".equals(name);
  }

  /**
   * 解析保留占位符。
   *
   * @return 解析结果；不是保留占位符时返回 null
   */
  public Object resolveReserved(String name, Map<String, Object> context) {
    return switch (name) {
      case "__CURRENT_USER_MAIL__" -> currentUserMail(context);
      case "__NOW__" -> LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE);
      default -> null;
    };
  }

  /** 触发用户邮箱：上下文只带 uid，这里现查（用户缓存，命中后不落库） */
  private String currentUserMail(Map<String, Object> context) {
    Object uidValue = context.get(AiToolContext.USER_UID);
    String uid = uidValue == null ? "" : String.valueOf(uidValue);
    if (uid.isBlank()) {
      return "";
    }
    User user = userCache.getUser(uid);
    return user == null || user.getMail() == null ? "" : user.getMail();
  }

  /**
   * 补缺：模型没给（或给了空串）的声明参数，用它的 {@code default} 顶上。
   *
   * @param parameters 参数声明
   * @param input      模型给的参数
   * @param context    工具上下文（保留占位符取值用）
   * @return 补完的新 Map，不改动入参
   */
  public Map<String, Object> applyDefaults(List<AiToolRegistry.ParamConfig> parameters,
      Map<String, Object> input, Map<String, Object> context) {
    Map<String, Object> filled = new LinkedHashMap<>(input);
    if (parameters == null) {
      return filled;
    }
    for (AiToolRegistry.ParamConfig parameter : parameters) {
      Object current = filled.get(parameter.getName());
      if (current != null && !String.valueOf(current).isBlank()) {
        // 模型给了值就用模型的，default 只在缺省/空值时生效
        continue;
      }
      if (parameter.getDefaultValue() == null) {
        continue;
      }
      Object value = resolveDefault(parameter.getName(), parameter.getDefaultValue(), context);
      if (value != null) {
        filled.put(parameter.getName(), value);
      }
    }
    return filled;
  }

  private Object resolveDefault(String parameterName, Object defaultValue, Map<String, Object> context) {
    if (!isPlaceholder(defaultValue)) {
      return defaultValue;
    }
    String placeholder = (String) defaultValue;
    Object resolved = resolveReserved(placeholder.substring(2, placeholder.length() - 1), context);
    if (resolved == null) {
      FWLogUtil.warn("工具参数 " + parameterName + " 的 default 无法解析: " + placeholder);
    }
    return resolved;
  }
}
