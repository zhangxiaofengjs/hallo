package com.hallo.api.chat.handler;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.WebhookEventType;
import com.hallo.api.common.vo.MarkdownSegment;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.GroupRepositoryMapper;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.mapper.parameter.SpaceRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.webhook.dto.WebhookEvent;
import com.hallo.api.webhook.handler.WebhookEventHandler;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;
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
  private final GroupRepositoryMapper groupRepositoryMapper;
  private final SpaceRepository spaceRepository;
  private final GroupMessageRepository groupMessageRepository;
  private final UserGroupRepository userGroupRepository;
  private final WsMessageSender wsMessageSender;
  private final UserCache userCache;

  @Override
  public WebhookEventType getEventType() {
    return WebhookEventType.MSG_SEND;
  }

  /**
   * 异步线程无请求上下文：先按 {@code caller}（群组 uid，全局唯一）反查所属空间，
   * 再用该空间回放并落库与推送。
   */
  @Override
  public void handle(WebhookEvent event) {
    try {
      String groupUid = event == null ? null : event.getCaller();
      GroupRepositoryParam param = new GroupRepositoryParam();
      param.setUid(groupUid);
      List<GroupRepositoryModel> groups = groupRepositoryMapper.getGroupList(param);
      if (groups.isEmpty()) {
        throw new BizException("webhook 目标群组不存在或未归属空间: " + groupUid);
      }
      Long spaceId = groups.get(0).getSpaceId();
      if (spaceId == null) {
        throw new BizException("webhook 目标群组未归属空间: " + groupUid);
      }
      SpaceRepositoryModel space = spaceRepository.getList(new SpaceRepositoryParam().setId(spaceId)).stream()
          .findFirst().orElse(null);
      if (space == null) {
        throw new BizException("webhook 目标空间不存在: " + spaceId);
      }

      SpaceContext.runWith(new SpaceScope(spaceId, space.getUid()), () -> doHandle(event));
    } catch (Exception e) {
      FWLogUtil.error(
          String.format("webhook MSG_SEND 处理失败 eventId=%s", event != null ? event.getEventId() : null),
          e);
      throw e instanceof RuntimeException re ? re : new RuntimeException(e);
    }
  }

  private void doHandle(WebhookEvent event) {
    MsgSendPayload payload = msgSendPayloadParser.parse(event);
    GroupRepositoryModel group = payload.getGroup();
    User habot = userCache.requireHalloBot();

    // 构造消息并落库（from=发送者, to=群组）
    List<MessageSegment> segments = new ArrayList<>();
    segments.add(new MarkdownSegment(payload.getContent()));
    if (payload.getMentionedUsers() != null) {
      for (UserRepositoryModel mentioned : payload.getMentionedUsers()) {
        segments.add(new MentionSegment(mentioned.getUid(), mentioned.getNickname()));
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
    UserGroupRepositoryParam ugParam = new UserGroupRepositoryParam();
    ugParam.setGroupId(group.getId());
    List<String> uids = userGroupRepository.getUserGroupList(ugParam).stream()
        .map(UserGroupRepositoryModel::getUserUid)
        .collect(Collectors.toList());
    wsMessageSender.sendMessageEvent(uids, message);
    FWLogUtil.info(String.format("webhook 消息已转发到群组 groupUid=%s sender=%s messageId=%s", group.getUid(),
        payload.getSenderAccount(), messageModel.getId()));
  }
}
