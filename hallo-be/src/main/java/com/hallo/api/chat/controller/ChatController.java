package com.hallo.api.chat.controller;

import java.util.List;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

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