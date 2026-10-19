package com.hallo.api.components.ai;

/**
 * AI 工具上下文键：{@code AiBot} 随 ChatClient 的 toolContext 传给工具回调，
 * HTTP 工具（{@link AiHttpToolCallback}）与本地工具（{@link AiLocalTool}）共用。
 *
 * <p>
 * 只放最小集合：<b>谁</b>（{@link #USER_UID}）、<b>在哪个空间</b>（{@link #SPACE_SCOPE}）、
 * <b>哪个会话</b>（{@link #CHAT_TYPE} / {@link #CHAT_UID}）、<b>客户端时区</b>（{@link #TIME_ZONE}）。
 * 邮箱、昵称等其它资料由使用方按 uid 现查，不再重复塞进上下文。
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
public final class AiToolContext {

  /** 触发用户 uid：谁在跟机器人说话（推送用户事件、按 uid 查资料都用它） */
  public static final String USER_UID = "_TOOL_CONTEXT_userUid";

  /**
   * 触发消息所在空间（{@link com.hallo.fw.context.SpaceScope}）：
   * 工具回调跑在 Reactor 的 boundedElastic 线程上，调用线程的 SpaceContext 不会跟过去，
   * 由 {@link SpaceAwareToolCallback} 取出后回放。
   */
  public static final String SPACE_SCOPE = "_TOOL_CONTEXT_spaceScope";

  /** 触发消息所在会话类型（{@code UserType} 名：USER / GROUP） */
  public static final String CHAT_TYPE = "_TOOL_CONTEXT_chatType";

  /** 触发消息所在会话的对端 uid：群聊为群 uid，私聊为对方 uid */
  public static final String CHAT_UID = "_TOOL_CONTEXT_chatUid";

  /** 触发消息的客户端时区（IANA）：本地工具写定时任务时按它解释 cron 时刻 */
  public static final String TIME_ZONE = "_TOOL_CONTEXT_timeZone";

  private AiToolContext() {
  }
}
