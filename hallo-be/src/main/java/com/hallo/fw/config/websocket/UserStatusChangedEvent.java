package com.hallo.fw.config.websocket;

import com.hallo.api.common.enums.UserStatus;

/**
 * 用户上下线信号：由 {@link UserPresenceTracker} 依据会话台账判定出「首个会话建立」
 * 或「最后一个会话结束」后发布，是 fw 交给 chat 业务层的唯一在线状态输入。
 * <p>
 * 带 uid、目标状态与所在空间：空间化之后「在线」不再是账号的全局属性，而是「该账号在某个
 * 空间里在线」——同一账号在两个空间各开一个端时，两个空间的上线是两次独立事件，缺了空间就
 * 无法区分是谁在哪个空间上线。消费方据此回放 {@link com.hallo.fw.context.SpaceContext}，
 * 因为它的好友/群成员查询与推送都是按空间过滤的。
 * <p>
 * 事件留在 fw 而消费方在 api，依赖方向 api → fw 是允许的；反过来放 api 就会让 fw
 * 反过来引用 api，违反分层。
 *
 * @param userUid  状态变化的用户 uid
 * @param spaceUid 状态变化所在空间的 uid
 * @param status   变化后的状态（{@link UserStatus#ONLINE} 或 {@link UserStatus#OFFLINE}）
 * @author zhangxiaofeng
 */
public record UserStatusChangedEvent(String userUid, String spaceUid, UserStatus status) {
}
