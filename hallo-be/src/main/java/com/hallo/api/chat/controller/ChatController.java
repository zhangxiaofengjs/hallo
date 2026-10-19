package com.hallo.api.chat.controller;

import java.security.Principal;

import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;

import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.chat.dto.request.ChatMessageRecallRequest;
import com.hallo.api.chat.service.ChatService;
import com.hallo.api.common.dto.Message;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * WebSocket 聊天控制器。
 */
@Controller
@RequiredArgsConstructor
public class ChatController {

  private final ChatService chatService;

  @MessageMapping("/send-message")
  public void sendMessage(@Payload Message message,
      @Header(name = "timeZone", required = false) String timeZone) {
    chatService.sendMessage(message, timeZone);
  }

  @MessageMapping("/chat.read")
  public void markAsRead(@Payload ChatMessage chatMessage) {
    chatService.markAsRead(chatMessage);
  }

  @MessageMapping("/chat.recall")
  public void recallMessage(@Payload ChatMessageRecallRequest request, Principal principal) {
    if (principal == null) {
      FWLogUtil.warn("撤回消息失败：未认证 messageId={}", request.getMessageId());
      return;
    }
    chatService.recallMessage(request, principal.getName());
  }
}
