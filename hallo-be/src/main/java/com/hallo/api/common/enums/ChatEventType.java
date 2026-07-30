package com.hallo.api.common.enums;

/**
 * 聊天事件类型枚举
 *
 * @author shenshijia
 * @date 2026/07/30
 */
public enum ChatEventType {
    CHAT,   // 普通聊天消息
    JOIN,   // 用户加入通知
    LEAVE,  // 用户离开通知
    TYPING, // 用户正在输入
    READ,   // 消息已读通知
    VIEW    // 用户进入/离开聊天界面
}
