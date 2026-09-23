package com.hallo.fw.config.websocket;

import com.hallo.api.common.enums.UserStatus;

/**
 * 用户上下线信号：由 {@link UserPresenceTracker} 依据会话台账判定出「首个会话建立」
 * 或「最后一个会话结束」后发布，是 fw 交给 chat 业务层的唯一在线状态输入。
 * <p>
 * 只带 uid 与目标状态：会话怎么来的、有几个、结束信号是谁报的，都是 fw 的内部账，
 * chat 层只需要知道「这个人现在是什么状态」，据此广播给其好友即可。
 * <p>
 * 事件留在 fw 而消费方在 api，依赖方向 api → fw 是允许的；反过来放 api 就会让 fw
 * 反过来引用 api，违反分层。
 *
 * @param userUid 状态变化的用户 uid
 * @param status  变化后的状态（{@link UserStatus#ONLINE} 或 {@link UserStatus#OFFLINE}）
 * @author zhangxiaofeng
 */
public record UserStatusChangedEvent(String userUid, UserStatus status) {
}
