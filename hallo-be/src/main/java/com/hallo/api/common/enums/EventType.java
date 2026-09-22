package com.hallo.api.common.enums;

/**
 * WebSocket 事件类型枚举
 */
public enum EventType {
    FRIEND_REMOVED,
    FRIEND_ADDED,
    RECALL_FAILED,
    USER_ONLINE,
    USER_OFFLINE,
    ANNOUNCEMENT_CREATED,
    ANNOUNCEMENT_UPDATED,
    ANNOUNCEMENT_DELETED,
    ANNOUNCEMENT_PINNED,
    ANNOUNCEMENT_READ,
    /** 群成员加入 */
    GROUP_MEMBER_ADDED,
    /** 群成员退出/被移出 */
    GROUP_MEMBER_REMOVED,
    GROUP_UPDATED,
    GROUP_USER_CHANGED,
    GROUP_ROLE_CHANGED
}
