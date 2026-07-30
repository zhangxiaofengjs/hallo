package com.hallo.api.chat.controller;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.chat.service.ChatService;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.enums.ChatEventType;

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

  private final SimpMessagingTemplate messagingTemplate;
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
   * 上线
   *
   * @param chatMessage
   */
  @MessageMapping("/status")
  public void online(@Payload ChatMessage chatMessage) {

  }

  // 处理用户正在输入的通知
  @MessageMapping("/chat.typing")
  public void typing(@Payload ChatMessage chatMessage) {
    chatMessage.setType(ChatEventType.TYPING);

    // 发送通知给接收者
    messagingTemplate.convertAndSendToUser(
        chatMessage.getFromId().toString(),
        "/queue/typing",
        chatMessage);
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
    chatMessage.setType(ChatEventType.JOIN);
    chatMessage.setContent(chatMessage.getFromId() + " 已上线");

    // 广播用户加入通知
    messagingTemplate.convertAndSend("/topic/public", chatMessage);
  }

  // 处理用户离开通知
  @MessageMapping("/chat.leave")
  public void leave(@Payload ChatMessage chatMessage) {
    chatMessage.setType(ChatEventType.LEAVE);
    chatMessage.setContent(chatMessage.getFromId() + " 已离线");

    // 广播用户离开通知
    messagingTemplate.convertAndSend("/topic/public", chatMessage);
  }
}