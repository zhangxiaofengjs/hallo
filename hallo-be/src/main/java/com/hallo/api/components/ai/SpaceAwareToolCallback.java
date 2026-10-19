package com.hallo.api.components.ai;

import java.util.Map;

import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;

import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

/**
 * 工具回调包装：Spring AI 把工具调用（以及流式分片）调度到 Reactor 的 boundedElastic
 * 线程上，调用线程的 ThreadLocal（{@link SpaceContext}）不会跟过去。
 *
 * <p>
 * 本地工具要推 WebSocket 用户事件、按空间读写数据，都依赖空间上下文，所以执行前先回放。
 * 空间由 {@link AiBot} 放进 toolContext（{@link AiToolContext#SPACE_SCOPE}）；取不到就
 * 按原样调用——不猜空间。
 *
 * @author zhangxiaofeng
 * @create 2026年10月19日
 */
public class SpaceAwareToolCallback implements ToolCallback {

  private final ToolCallback delegate;

  public SpaceAwareToolCallback(ToolCallback delegate) {
    this.delegate = delegate;
  }

  @Override
  public ToolDefinition getToolDefinition() {
    return delegate.getToolDefinition();
  }

  @Override
  public String call(String toolInput) {
    return delegate.call(toolInput);
  }

  @Override
  public String call(String toolInput, ToolContext toolContext) {
    Map<String, Object> context = toolContext == null ? null : toolContext.getContext();
    Object scope = context == null ? null : context.get(AiToolContext.SPACE_SCOPE);
    if (scope instanceof SpaceScope spaceScope) {
      return SpaceContext.runWith(spaceScope, () -> delegate.call(toolInput, toolContext));
    }
    return delegate.call(toolInput, toolContext);
  }
}
