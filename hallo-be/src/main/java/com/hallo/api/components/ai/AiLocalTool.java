package com.hallo.api.components.ai;

import java.util.Map;

/**
 * AI 本地工具：不走 HTTP，由 Java 代码直接执行（如推送 WebSocket 用户事件）。
 *
 * <p>实现类注册为 Spring Bean，在 {@code ai.tools} 配置里用 {@code handler} 字段按
 * {@link #name()} 引用；未声明 handler 的工具仍按 HTTP 方式调用。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public interface AiLocalTool {

  /** 工具标识：与 ai.tools 配置里的 handler 值一致 */
  String name();

  /**
   * 执行工具。
   *
   * @param input   LLM 传入的参数（已解析为 Map）
   * @param context 工具上下文，键见 {@link AiToolContext}
   * @return 回给大模型的文本结果
   */
  String call(Map<String, Object> input, Map<String, Object> context);

  /** 取入参/上下文里的文本值：null 转空串并去首尾空白 */
  static String text(Object value) {
    return value == null ? "" : String.valueOf(value).trim();
  }
}
