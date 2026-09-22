package com.hallo.api.chat.controller;

import java.security.Principal;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.chat.dto.request.ChatMessageRecallRequest;
import com.hallo.api.chat.dto.request.OnlineEvent;
import com.hallo.api.chat.service.ChatService;
import com.hallo.api.common.dto.Message;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * websocket 聊天控制器
 *
 * @author zhangxiaofeng
 * @create 2025年10月3日 14:45:14
 */
@Controller
@RequiredArgsConstructor
public class ChatController {

  private final ChatService chatService;

  /**
   * 处理发送消息
   *
   * @param message
   */
  @MessageMapping("/send-message")
  public void sendMessage(@Payload Message message) {
    chatService.sendMessage(message);
  }

  /**
   * 上线通知：前端建立 WebSocket 连接后自动发送
   */
  @MessageMapping("/online")
  public void online(@Payload OnlineEvent onlineEvent, SimpMessageHeaderAccessor headerAccessor) {
    String userUid = onlineEvent != null ? onlineEvent.getUserUid() : null;
    if (userUid == null || userUid.isEmpty()) {
      return;
    }
    chatService.online(userUid, headerAccessor.getSessionId());
  }

  /**
   * 处理消息已读通知
   *
   * @param chatMessage
   */
  @MessageMapping("/chat.read")
  public void markAsRead(@Payload ChatMessage chatMessage) {
    chatService.markAsRead(chatMessage);
  }

  // 处理用户加入通知
  @MessageMapping("/chat.join")
  public void join(@Payload ChatMessage chatMessage) {
    chatService.join(chatMessage);
  }

  // 处理用户离开通知
  @MessageMapping("/chat.leave")
  public void leave(@Payload ChatMessage chatMessage) {
    chatService.leave(chatMessage);
  }

  /**
   * 撤回消息（仅发送者本人可撤回）
   *
   * @param request 撤回请求
   */
  @MessageMapping("/chat.recall")
  public void recallMessage(@Payload ChatMessageRecallRequest request, Principal principal) {
    if (principal == null) {
      FWLogUtil.warn("撤回消息失败：未认证 messageId={}", request.getMessageId());
      return;
    }
    chatService.recallMessage(request, principal.getName());
  }
}
