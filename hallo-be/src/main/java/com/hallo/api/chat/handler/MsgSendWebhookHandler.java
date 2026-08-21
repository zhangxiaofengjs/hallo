package com.hallo.api.chat.handler;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.WebhookEventType;
import com.hallo.api.common.vo.TextSegment;
import com.hallo.api.group.mapper.GroupUserMapper;
import com.hallo.api.message.mapper.GroupMessageMapper;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.api.webhook.handler.WebhookEventHandler;
import com.hallo.fw.context.OnlineUserContext;
import com.hallo.fw.util.FWDate;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * MSG_SEND 事件处理器：将 webhook 消息转发到指定群组（落库 + 广播给群成员）
 *
 * @author zhangxiaofeng
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MsgSendWebhookHandler implements WebhookEventHandler {

  private final MsgSendPayloadParser msgSendPayloadParser;
  private final GroupMessageMapper groupMessageMapper;
  private final GroupUserMapper groupUserMapper;
  private final SimpMessagingTemplate messagingTemplate;
  private final OnlineUserContext onlineUserContext;

  @Override
  public WebhookEventType getEventType() {
    return WebhookEventType.MSG_SEND;
  }

  @Override
  public void handle(WebhookEvent event) {
    MsgSendPayload payload = msgSendPayloadParser.parse(event);
    GroupRepositoryModel group = payload.getGroup();
    User habot = onlineUserContext.getHalloBot();

    // 构造消息并落库（from=发送者, to=群组）
    TextSegment segment = new TextSegment(payload.getContent(), null);
    MessageModel messageModel = new MessageModel()
        .setFromId(habot.getId())
        .setToId(group.getId())
        .setContent(List.of(segment))
        .setStatus(0)
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(habot.getId())
        .setUpdatedUserId(habot.getId());
    groupMessageMapper.add(messageModel);

    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(habot));
    message.setTo(MessageUserRef.of(group));
    message.setContent(List.of(segment));
    message.setStatus(0);
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));

    // 广播给所有群成员
    List<UserRepositoryModel> users = groupUserMapper.getUsersByGroupId(group.getId());
    for (UserRepositoryModel user : users) {
      messagingTemplate.convertAndSend("/user/" + user.getUid() + "/message", message);
    }
    log.info("webhook 消息已转发到群组 groupUid={} sender={} messageId={}", payload.getGroupUid(),
        payload.getSenderAccount(), messageModel.getId());
  }
}
