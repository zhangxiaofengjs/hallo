package com.hallo.api.chat.controller;

import java.util.List;
import java.util.Map;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.chat.dto.request.ChatMessageRecallRequest;
import com.hallo.api.chat.dto.request.OnlineEvent;
import com.hallo.api.chat.service.ChatService;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.enums.ChatEventType;
import com.hallo.api.common.enums.EventType;
import com.hallo.api.common.enums.UserType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * websocket 聊天控制器
 *
 * @author zhangxiaofeng
 * @create 2025年10月3日 14:45:14
 */
@Controller
@Slf4j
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
   * 上线通知：前端建立 WebSocket 连接后自动发送
   */
  @MessageMapping("/online")
  public void online(@Payload OnlineEvent onlineEvent, SimpMessageHeaderAccessor headerAccessor) {
    String userUid = onlineEvent.getUserUid();
    if (userUid == null || userUid.isEmpty()) {
      return;
    }
    chatService.online(userUid, headerAccessor.getSessionId());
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

  /**
   * 撤回消息（仅发送者本人可撤回）
   *
   * @param request 撤回请求
   */
  @MessageMapping("/chat.recall")
  public void recallMessage(@Payload ChatMessageRecallRequest request) {
    try {
      Message recalled = chatService.recallMessage(request);

      // 推送撤回通知给发送者
      messagingTemplate.convertAndSend(
          "/user/" + recalled.getFrom().getUid() + "/message",
          recalled);

      // 群聊：推送给所有群成员
      if (request.getType() == UserType.GROUP) {
        List<String> userUids = chatService.getGroupUserUids(request.getPeerUid());
        for (String userUid : userUids) {
          if (!userUid.equals(recalled.getFrom().getUid())) {
            messagingTemplate.convertAndSend(
                "/user/" + userUid + "/message",
                recalled);
          }
        }
      } else {
        // 单聊：推送给对方
        messagingTemplate.convertAndSend(
            "/user/" + recalled.getTo().getUid() + "/message",
            recalled);
      }
    } catch (Exception e) {
      log.warn("撤回消息失败: messageId={}, fromUid={}", request.getMessageId(), request.getFromUid(), e);
      messagingTemplate.convertAndSend(
          "/user/" + request.getFromUid() + "/events",
          Map.of("eventType", EventType.RECALL_FAILED, "messageId", request.getMessageId()));
    }
  }

}
