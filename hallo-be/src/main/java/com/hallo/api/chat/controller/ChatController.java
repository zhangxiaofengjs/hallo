package com.hallo.api.chat.controller;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.context.event.EventListener;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.message.service.MessageService;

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
  private final MessageService messageService;

  // sessionId -> chatUid（正在浏览的聊天界面）
  private final Map<String, String> sessionViewMap = new ConcurrentHashMap<>();
  // sessionId -> userUid
  private final Map<String, String> sessionUserMap = new ConcurrentHashMap<>();

  // 处理发送消息
  @MessageMapping("/send-message")
  public void sendMessage(@Payload Message message) {
    // 保存消息到数据库
    messageService.save(message);

    // 补充文件信息（接收方需要 file.url 来展示图片/文件卡片）
    messageService.enrichFileInfo(message);

    // 发送消息给接收者
    // messagingTemplate.convertAndSendTo1User(
    // chatMessage.getReceiverId().toString(),
    // "/user/",
    // chatMessage);

    // 发送给自己（更新消息ID，更新状态)
    messagingTemplate.convertAndSend(
        "/user/" + message.getFrom().getUid() + "/message",
        message);

    // 群聊：发送给所有群成员
    if (message.getTo().getType() == UserType.GROUP) {
      String groupUid = message.getTo().getUid();
      List<String> userUids = messageService.getGroupUserUids(groupUid);
      for (String userUid : userUids) {
        // 不重复发给自己
        if (!userUid.equals(message.getFrom().getUid())) {
          messagingTemplate.convertAndSend(
              "/user/" + userUid + "/message",
              message);
          // 只有正在浏览该群聊的成员才立刻已读
          boolean isViewing = sessionUserMap.entrySet().stream()
              .filter(e -> e.getValue().equals(userUid))
              .anyMatch(e -> groupUid.equals(sessionViewMap.get(e.getKey())));
          if (isViewing) {
            messageService.markGroupMessageAsRead(groupUid, userUid, message.getId());
          }
        }
      }
    } else {
      // 单聊：发送给对方
      messagingTemplate.convertAndSend(
          "/user/" + message.getTo().getUid() + "/message",
          message);
    }
    // messagingTemplate.convertAndSend(
    // "/topic",
    // chatMessage);
  }

  /**
   * 用户进入/离开聊天界面
   *
   * @param chatMessage
   * @param headerAccessor
   */
  @MessageMapping("/chat.view")
  public void view(@Payload ChatMessage chatMessage, SimpMessageHeaderAccessor headerAccessor) {
    if (chatMessage.getType() != ChatMessage.MessageType.VIEW) {
      return;
    }
    String sessionId = headerAccessor.getSessionId();
    String userUid = chatMessage.getFromId();
    String chatUid = chatMessage.getToId();
    if (sessionId == null || userUid == null || chatUid == null) {
      return;
    }
    if ("enter".equals(chatMessage.getContent())) {
      sessionViewMap.put(sessionId, chatUid);
      sessionUserMap.put(sessionId, userUid);
    } else if ("leave".equals(chatMessage.getContent())) {
      sessionViewMap.remove(sessionId);
      sessionUserMap.remove(sessionId);
    }
  }

  /**
   * 断开时清理该会话的视图记录
   * @param event
   */
  @EventListener
  public void onDisconnect(SessionDisconnectEvent event) {
    String sessionId = event.getSessionId();
    sessionUserMap.remove(sessionId);
    sessionViewMap.remove(sessionId);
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
    chatMessage.setType(ChatMessage.MessageType.TYPING);

    // 发送通知给接收者
    messagingTemplate.convertAndSendToUser(
        chatMessage.getFromId().toString(),
        "/queue/typing",
        chatMessage);
  }

  // 处理消息已读通知
  @MessageMapping("/chat.read")
  public void markAsRead(@Payload ChatMessage chatMessage) {
    // 标记消息为已读
    if (chatMessage.getType() == ChatMessage.MessageType.READ) {
      if (UserType.USER.getValue().equals(chatMessage.getTargetType())) {
        // 单聊
        messageService.markUserMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
      } else {
        // 群聊
        if (chatMessage.getLastReadMessageId() != null && chatMessage.getLastReadMessageId() > 0) {
          messageService.markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId(), chatMessage.getLastReadMessageId());
        } else {
          messageService.markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
        }
      }
    }
  }

  // 处理用户加入通知
  @MessageMapping("/chat.join")
  public void join(@Payload ChatMessage chatMessage) {
    chatMessage.setType(ChatMessage.MessageType.JOIN);
    chatMessage.setContent(chatMessage.getFromId() + " 已上线");

    // 广播用户加入通知
    messagingTemplate.convertAndSend("/topic/public", chatMessage);
  }

  // 处理用户离开通知
  @MessageMapping("/chat.leave")
  public void leave(@Payload ChatMessage chatMessage) {
    chatMessage.setType(ChatMessage.MessageType.LEAVE);
    chatMessage.setContent(chatMessage.getFromId() + " 已离线");

    // 广播用户离开通知
    messagingTemplate.convertAndSend("/topic/public", chatMessage);
  }
}