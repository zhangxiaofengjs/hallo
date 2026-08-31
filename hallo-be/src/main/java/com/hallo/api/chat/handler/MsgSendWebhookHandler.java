package com.hallo.api.chat.handler;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.WebhookEventType;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.TextSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.api.webhook.handler.WebhookEventHandler;
import com.hallo.fw.context.OnlineUserContext;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

/**
 * MSG_SEND 事件处理器：将 webhook 消息转发到指定群组（落库 + 广播给群成员）
 *
 * @author zhangxiaofeng
 */
@Service
@RequiredArgsConstructor
public class MsgSendWebhookHandler implements WebhookEventHandler {

  private final MsgSendPayloadParser msgSendPayloadParser;
  private final GroupMessageRepository groupMessageRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserRepository userRepository;
  private final WsMessageSender wsMessageSender;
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
    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new TextSegment(payload.getContent(), null));
    if (payload.getMentionList() != null) {
      // 逐个解析被 @ 用户（账号、uid、邮箱），查不到跳过，按 uid 去重
      Set<String> seenUids = new LinkedHashSet<>();
      for (String mention : payload.getMentionList()) {
        UserRepositoryModel mentioned = userRepository.getUserByAccount(mention);
        if (mentioned == null) {
          mentioned = userRepository.getUserByUid(mention);
        }
        if (mentioned == null) {
          mentioned = userRepository.getUserByMail(mention);
        }
        if (mentioned != null && seenUids.add(mentioned.getUid())) {
          segments.add(new MentionSegment(mentioned.getUid(), mentioned.getNickname()));
        }
      }
    }
    MessageRepositoryModel messageModel = new MessageRepositoryModel()
        .setFromId(habot.getId())
        .setToId(group.getId())
        .setContent(segments)
        .setStatus(0)
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(habot.getId())
        .setUpdatedUserId(habot.getId());
    groupMessageRepository.add(messageModel);

    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(habot));
    message.setTo(MessageUserRef.of(group));
    message.setContent(segments);
    message.setStatus(0);
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));

    // 广播给所有群成员
    List<Long> userIds = userGroupRepository.getUserGroupList(group.getId()).stream()
        .map(UserGroupRepositoryModel::getUserId)
        .collect(Collectors.toList());
    List<UserRepositoryModel> users = userRepository.getUserListByIds(userIds);
    wsMessageSender.sendMessageToUsers(
        users.stream().map(UserRepositoryModel::getUid).collect(Collectors.toList()), message);
    FWLogUtil.info(String.format("webhook 消息已转发到群组 groupUid=%s sender=%s messageId=%s", group.getUid(),
        payload.getSenderAccount(), messageModel.getId()));
  }
}
