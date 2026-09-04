package com.hallo.api.message.service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.message.dto.request.MessageRequest;
import com.hallo.api.message.mapper.GroupMessageMapper;
import com.hallo.api.message.mapper.UserMessageMapper;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
import com.hallo.api.message.mapper.parameter.MessageParameter;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MessageService {

  private final UserMessageMapper userMessageMapper;

  private final GroupMessageMapper groupMessageMapper;

  private final GroupRepository groupRepository;

  private final UserRepository userRepository;

  private final UserGroupRepository userGroupRepository;

  private final GroupMessageRepository groupMessageRepository;

  private final UserMessageRepository userMessageRepository;

  /** 默认每次加载消息条数 */
  private static final int DEFAULT_LIMIT = 10;

  /**
   * 取得当前用户与指定目标的消息记录
   *
   * @param request 指定目标
   * @return
   */
  public List<Message> getLoginUserMessages(MessageRequest request) {
    if (request.getRootId() != null) {
      return loadThreadReplies(request);
    }
    if (request.getType() == UserType.GROUP) {
      return loadGroupMessages(request);
    }
    if (request.getType() == UserType.USER) {
      return loadUserMessages(request);
    }
    return BizException.throwException("未知的消息类型:{}", request.getType());
  }

  /**
   * 加载群聊消息
   */
  private List<Message> loadGroupMessages(MessageRequest request) {
    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(request.getUid());
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      return FWList.create();
    }
    GroupModel group = new GroupModel();
    BeanUtils.copyProperties(groupList.get(0), group);

    MessageParameter parameter = new MessageParameter();
    parameter.setTo(group.getId());
    parameter.setForward(request.isForward());
    parameter.setAnchorId(request.getAnchorId());
    parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
    parameter.setRootId(request.getRootId());
    // 群聊无 c_read 列，已读状态由登录用户的已读游标实时计算
    parameter.setLoginUserId(SecurityContext.getUserId());
    List<MessageModel> messageList = groupMessageMapper.getMessageList(parameter);

    List<Message> messages = toGroupMessages(messageList, group);
    enrichThreadSummary(messages, true);
    return messages;
  }

  /**
   * 加载单聊消息
   */
  private List<Message> loadUserMessages(MessageRequest request) {
    UserRepositoryModel user = userRepository.getUserByUid(request.getUid());
    if (user == null) {
      return BizException.throwException("指定用户不存在:{}", request.getUid());
    }
    UserModel other = new UserModel();
    BeanUtils.copyProperties(user, other);

    MessageParameter parameter = new MessageParameter();
    parameter.setFrom(SecurityContext.getUserId());
    parameter.setTo(other.getId());
    parameter.setForward(request.isForward());
    parameter.setAnchorId(request.getAnchorId());
    parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
    parameter.setRootId(request.getRootId());
    List<MessageModel> messageList = userMessageMapper.getMessageList(parameter);

    List<Message> messages = toUserMessages(messageList, other);
    enrichThreadSummary(messages, false);
    return messages;
  }

  /**
   * 将群聊消息映射为 Message 列表（批量补齐发送者信息）
   */
  private List<Message> toGroupMessages(List<MessageModel> messageList, GroupModel group) {
    // 批量查询所有发送者，避免 N+1
    List<Long> senderIds = messageList.stream()
        .map(MessageModel::getFromId)
        .distinct()
        .collect(Collectors.toList());
    final Map<Long, UserRepositoryModel> senderMap;
    if (!senderIds.isEmpty()) {
      senderMap = userRepository.getUserListByIds(senderIds).stream()
          .collect(Collectors.toMap(UserRepositoryModel::getId, Function.identity()));
    } else {
      senderMap = Collections.emptyMap();
    }

    return messageList.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setTo(MessageUserRef.of(User.from(group)));
      message.setContent(m.getContent());
      message.setThreadId(m.getThreadId());
      message.setStatus(m.getStatus());
      message.setRead(m.getRead());
      message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
      UserRepositoryModel sender = senderMap.get(m.getFromId());
      if (sender != null) {
        UserModel dto = new UserModel();
        BeanUtils.copyProperties(sender, dto);
        message.setFrom(MessageUserRef.of(User.from(dto)));
      }
      return message;
    }).collect(Collectors.toList());
  }

  /**
   * 将单聊消息映射为 Message 列表
   */
  private List<Message> toUserMessages(List<MessageModel> messageList, UserModel other) {
    return messageList.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setContent(m.getContent());
      message.setThreadId(m.getThreadId());
      message.setStatus(m.getStatus());
      message.setRead(m.getRead());
      message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
      if (m.getFromId().equals(other.getId())) {
        message.setFrom(MessageUserRef.of(User.from(other)));
        message.setTo(MessageUserRef.of(SecurityContext.getUser()));
      } else {
        message.setTo(MessageUserRef.of(User.from(other)));
        message.setFrom(MessageUserRef.of(SecurityContext.getUser()));
      }
      return message;
    }).collect(Collectors.toList());
  }

  /**
   * 加载消息列回复：会话上下文（单聊对端/群）由根消息自身推导，请求里的 uid 不使用
   */
  private List<Message> loadThreadReplies(MessageRequest request) {
    Message root = getMessageById(request.getRootId(), request.getType());
    if (root == null) {
      return BizException.throwException("消息列根消息不存在:{}", request.getRootId());
    }
    MessageParameter parameter = new MessageParameter();
    parameter.setRootId(request.getRootId());
    parameter.setForward(request.isForward());
    parameter.setAnchorId(request.getAnchorId());
    parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);

    if (request.getType() == UserType.GROUP) {
      parameter.setTo(root.getTo().getId());
      parameter.setLoginUserId(SecurityContext.getUserId());
      GroupRepositoryParam groupParam = new GroupRepositoryParam();
      groupParam.setId(root.getTo().getId());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
      if (FWList.isEmpty(groupList)) {
        return BizException.throwException("消息列群组不存在:{}", root.getTo().getId());
      }
      GroupModel group = new GroupModel();
      BeanUtils.copyProperties(groupList.get(0), group);
      return toGroupMessages(groupMessageMapper.getMessageList(parameter), group);
    }

    Long loginUserId = SecurityContext.getUserId();
    Long peerId = root.getFrom().getId().equals(loginUserId)
        ? root.getTo().getId()
        : root.getFrom().getId();
    parameter.setFrom(loginUserId);
    parameter.setTo(peerId);
    List<UserRepositoryModel> users = userRepository.getUserListByIds(List.of(peerId));
    if (FWList.isEmpty(users)) {
      return BizException.throwException("消息列对方用户不存在:{}", peerId);
    }
    UserModel other = new UserModel();
    BeanUtils.copyProperties(users.get(0), other);
    return toUserMessages(userMessageMapper.getMessageList(parameter), other);
  }

  /**
   * 按 id 取单条消息（消息列根消息懒校验；不存在返回 null）
   *
   * <p>
   * 越权防护：单聊要求登录者是该消息的 from/to 之一；群聊要求登录者是群成员，
   * 否则抛 BizException（消息 id 自增可枚举，不能裸查）。
   */
  public Message getMessageById(Long id, UserType type) {
    if (id == null) {
      return null;
    }
    Long loginUserId = SecurityContext.getUserId();
    if (type == UserType.GROUP) {
      MessageRepositoryModel m = groupMessageRepository.getMessageById(id);
      if (m == null) {
        return null;
      }
      GroupRepositoryParam groupParam = new GroupRepositoryParam();
      groupParam.setId(m.getToId());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
      if (FWList.isEmpty(groupList)) {
        return null;
      }
      GroupModel group = new GroupModel();
      BeanUtils.copyProperties(groupList.get(0), group);
      boolean member = userGroupRepository.getUserGroupList(group.getId()).stream()
          .anyMatch(ug -> ug.getUserId() != null && ug.getUserId().equals(loginUserId));
      if (!member) {
        return BizException.throwException("无权查看该消息");
      }
      Message message = new Message();
      message.setId(m.getId());
      message.setTo(MessageUserRef.of(User.from(group)));
      message.setContent(m.getContent());
      message.setThreadId(m.getThreadId());
      message.setStatus(m.getStatus());
      message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
      List<UserRepositoryModel> senders = userRepository.getUserListByIds(List.of(m.getFromId()));
      if (!FWList.isEmpty(senders)) {
        UserModel dto = new UserModel();
        BeanUtils.copyProperties(senders.get(0), dto);
        message.setFrom(MessageUserRef.of(User.from(dto)));
      }
      return message;
    }
    MessageRepositoryModel m = userMessageRepository.getMessageById(id);
    if (m == null) {
      return null;
    }
    if (!loginUserId.equals(m.getFromId()) && !loginUserId.equals(m.getToId())) {
      return BizException.throwException("无权查看该消息");
    }
    List<UserRepositoryModel> users = userRepository
        .getUserListByIds(List.of(m.getFromId(), m.getToId()));
    Map<Long, UserRepositoryModel> userMap = users.stream()
        .collect(Collectors.toMap(UserRepositoryModel::getId, Function.identity()));
    Message message = new Message();
    message.setId(m.getId());
    message.setContent(m.getContent());
    message.setThreadId(m.getThreadId());
    message.setStatus(m.getStatus());
    message.setRead(m.getRead());
    message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
    UserRepositoryModel from = userMap.get(m.getFromId());
    if (from != null) {
      UserModel dto = new UserModel();
      BeanUtils.copyProperties(from, dto);
      message.setFrom(MessageUserRef.of(User.from(dto)));
    }
    // to = 消息列中的会话对方（非登录者）：登录者即根作者时 to 为原接收者，否则 to 为根作者本人。
    // 消息列页发送回复以 root.to 为路由目标，必须指向对方而不能是登录者自己。
    Long peerId = loginUserId.equals(m.getFromId()) ? m.getToId() : m.getFromId();
    UserRepositoryModel to = userMap.get(peerId);
    if (to != null) {
      UserModel dto = new UserModel();
      BeanUtils.copyProperties(to, dto);
      message.setTo(MessageUserRef.of(User.from(dto)));
    }
    return message;
  }

  /**
   * 主会话消息批量附带消息列摘要（replyCount + 最近 3 个参与者），避免 N+1
   */
  private void enrichThreadSummary(List<Message> messages, boolean group) {
    if (FWList.isEmpty(messages)) {
      return;
    }
    List<Long> rootIds = messages.stream()
        .map(Message::getId)
        .filter(java.util.Objects::nonNull)
        .collect(Collectors.toList());
    if (rootIds.isEmpty()) {
      return;
    }
    Long loginUserId = SecurityContext.getUserId();
    List<ReplyCountModel> replyCounts = group
        ? groupMessageRepository.getReplyCounts(rootIds, loginUserId)
        : userMessageRepository.getReplyCounts(rootIds, loginUserId);
    Map<Long, Integer> countMap = replyCounts.stream()
        .collect(Collectors.toMap(ReplyCountModel::getRootId, ReplyCountModel::getReplyCount));
    Map<Long, Boolean> unreadMap = replyCounts.stream()
        .collect(Collectors.toMap(ReplyCountModel::getRootId, ReplyCountModel::getUnread));
    List<ThreadParticipantModel> participantRows = group
        ? groupMessageRepository.getThreadParticipants(rootIds)
        : userMessageRepository.getThreadParticipants(rootIds);
    Map<Long, List<ThreadParticipantModel>> participantMap = participantRows.stream()
        .collect(Collectors.groupingBy(ThreadParticipantModel::getRootId));
    for (Message message : messages) {
      message.setReplyCount(countMap.getOrDefault(message.getId(), 0));
      // 未读：仅关注者且存在比已读游标更新的他人回复（rootId 无查询行时按 false 处理）
      message.setThreadUnread(Boolean.TRUE.equals(unreadMap.get(message.getId())));
      List<ThreadParticipantModel> participants = participantMap.get(message.getId());
      if (!FWList.isEmpty(participants)) {
        message.setThreadParticipants(participants.stream()
            .map(p -> new MessageUserRef()
                .setId(p.getUserId())
                .setUid(p.getUid())
                .setNickname(p.getNickname())
                .setAvatar(p.getAvatar())
                .setType(UserType.USER))
            .collect(Collectors.toList()));
      }
    }
  }

}
