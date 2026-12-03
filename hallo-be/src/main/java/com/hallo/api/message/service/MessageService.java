package com.hallo.api.message.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageReaction;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.message.dto.request.MessageContextRequest;
import com.hallo.api.message.dto.request.MessageRequest;
import com.hallo.api.message.dto.request.MessageSearchRequest;
import com.hallo.api.message.mapper.GroupMessageMapper;
import com.hallo.api.message.mapper.MessageReactionMapper;
import com.hallo.api.message.mapper.UserMessageMapper;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.model.MessageReactionModel;
import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
import com.hallo.api.message.mapper.parameter.GroupMessageParameter;
import com.hallo.api.message.mapper.parameter.UserMessageParameter;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.MessageReactionRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWString;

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

  private final MessageReactionRepository messageReactionRepository;

  private final MessageReactionMapper messageReactionMapper;

  private final WsMessageSender wsMessageSender;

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
      GroupMessageParameter parameter = new GroupMessageParameter();
      parameter.setToUid(request.getUid());
      parameter.setForward(request.isForward());
      parameter.setAnchorId(request.getAnchorId());
      parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
      // 群聊无 c_read 列，已读状态由登录用户的已读游标实时计算
      parameter.setSelfId(SecurityContext.getUserId());
      parameter.setSpaceId(SpaceContext.requireSpaceId());
      List<MessageModel> messageList = groupMessageMapper.getMessageList(parameter);

      List<Message> messages = messageList.stream().map(Message::of).collect(Collectors.toList());
      maskRecalledContent(messages, SecurityContext.getUserId());
      enrichReactionSummary(messages, UserType.GROUP, SecurityContext.getUserId());
      enrichThreadSummary(messages, true);
      return messages;
    } else if (request.getType() == UserType.USER) {
      UserRepositoryModel peer = userRepository.getUserByUid(request.getUid());
      if (peer == null) {
        return BizException.throwException("指定用户不存在:{}", request.getUid());
      }
      UserMessageParameter parameter = new UserMessageParameter();
      parameter.setSelfId(SecurityContext.getUserId());
      parameter.setPeerId(peer.getId());
      parameter.setForward(request.isForward());
      parameter.setAnchorId(request.getAnchorId());
      parameter.setLimit(request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT);
      parameter.setSpaceId(SpaceContext.requireSpaceId());
      List<MessageModel> messageList = userMessageMapper.getMessageList(parameter);

      List<Message> messages = messageList.stream().map(Message::of).collect(Collectors.toList());
      maskRecalledContent(messages, SecurityContext.getUserId());
      enrichReactionSummary(messages, UserType.USER, SecurityContext.getUserId());
      enrichThreadSummary(messages, false);
      return messages;
    } else {
      return BizException.throwException("未知的消息类型:{}", request.getType());
    }
  }

  /**
   * 加载消息列回复：会话上下文（单聊对端/群）由根消息自身推导，请求里的 uid 不使用
   */
  private List<Message> loadThreadReplies(MessageRequest request) {
    Message root = getMessageById(request.getRootId(), request.getType());
    if (root == null) {
      return BizException.throwException("消息列根消息不存在:{}", request.getRootId());
    }
    int limit = request.getLimit() > 0 ? request.getLimit() : DEFAULT_LIMIT;
    if (request.getType() == UserType.GROUP) {
      GroupMessageParameter parameter = new GroupMessageParameter();
      parameter.setThreadId(request.getRootId());
      parameter.setForward(request.isForward());
      parameter.setAnchorId(request.getAnchorId());
      parameter.setLimit(limit);
      parameter.setToId(root.getTo().getId());
      parameter.setSelfId(SecurityContext.getUserId());
      parameter.setSpaceId(SpaceContext.requireSpaceId());
      List<Message> messages = groupMessageMapper.getMessageList(parameter).stream().map(Message::of)
          .collect(Collectors.toList());
      maskRecalledContent(messages, SecurityContext.getUserId());
      enrichReactionSummary(messages, UserType.GROUP, SecurityContext.getUserId());
      return appendRootIfLastPage(request, messages, root, limit);
    } else {
      Long selfId = SecurityContext.getUserId();
      Long peerId = root.getFrom().getId().equals(selfId)
          ? root.getTo().getId()
          : root.getFrom().getId();
      UserMessageParameter parameter = new UserMessageParameter();
      parameter.setThreadId(request.getRootId());
      parameter.setForward(request.isForward());
      parameter.setAnchorId(request.getAnchorId());
      parameter.setLimit(limit);
      parameter.setSelfId(selfId);
      parameter.setPeerId(peerId);
      parameter.setSpaceId(SpaceContext.requireSpaceId());
      List<Message> messages = userMessageMapper.getMessageList(parameter).stream().map(Message::of)
          .collect(Collectors.toList());
      maskRecalledContent(messages, selfId);
      enrichReactionSummary(messages, UserType.USER, selfId);
      return appendRootIfLastPage(request, messages, root, limit);
    }
  }

  /**
   * 消息列翻到更早方向的末页时把根消息并入结果：追加在 DESC 数组末尾，客户端反转后成为首项。
   * 更新方向（forward=true）与未到末页时不返回根消息。
   */
  private List<Message> appendRootIfLastPage(MessageRequest request, List<Message> messages, Message root,
      int limit) {
    if (request.isForward() || messages.size() >= limit) {
      return messages;
    }
    List<Message> result = new ArrayList<>(messages);
    result.add(root);
    return result;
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
    Long selfId = SecurityContext.getUserId();
    List<MessageModel> messageList;
    if (type == UserType.GROUP) {
      GroupMessageParameter parameter = new GroupMessageParameter();
      parameter.setId(id);
      parameter.setLimit(1);
      // 已读状态按登录用户的已读游标计算
      parameter.setSelfId(selfId);
      parameter.setSpaceId(SpaceContext.requireSpaceId());
      messageList = groupMessageMapper.getMessageList(parameter);
      if (messageList.isEmpty()) {
        return null;
      }
      MessageModel m = messageList.get(0);
      UserGroupRepositoryParam ugParam = new UserGroupRepositoryParam();
      ugParam.setGroupId(m.getToId());
      boolean member = userGroupRepository.getUserGroupList(ugParam).stream()
          .anyMatch(ug -> ug.getUserId() != null && ug.getUserId().equals(selfId));
      if (!member) {
        return BizException.throwException("无权查看该消息");
      }
      Message message = Message.of(m);
      maskRecalledContent(message, selfId);
      enrichReactionSummary(List.of(message), type, selfId);
      return message;
    } else {
      UserMessageParameter parameter = new UserMessageParameter();
      parameter.setId(id);
      parameter.setLimit(1);
      parameter.setSpaceId(SpaceContext.requireSpaceId());
      messageList = userMessageMapper.getMessageList(parameter);
      if (messageList.isEmpty()) {
        return null;
      }
      MessageModel m = messageList.get(0);
      if (!selfId.equals(m.getFromId()) && !selfId.equals(m.getToId())) {
        return BizException.throwException("无权查看该消息");
      }
      Message message = Message.of(m);
      // to = 消息列中的会话对方（非登录者）：登录者即接收者时指向发送者本人。
      // 消息列页发送回复以 root.to 为路由目标，必须指向对方而不能是登录者自己。
      if (selfId.equals(m.getToId())) {
        message.setTo(message.getFrom());
      }
      maskRecalledContent(message, selfId);
      enrichReactionSummary(List.of(message), type, selfId);
      return message;
    }
  }

  /**
   * 跨会话按关键词搜索当前用户参与的消息（单聊 + 群聊，包含消息列回复）。
   *
   * <p>
   * 结果复用 {@link Message} DTO：{@code from}=发送者、{@code to}=会话（单聊为对方、
   * 群聊为群），前端据此展示与跳转。命中消息列回复时携带 threadId，供前端打开消息列定位。
   */
  public List<Message> searchMessages(MessageSearchRequest request) {
    String keyword = request.getKeyword();
    if (keyword == null || keyword.trim().isEmpty()) {
      return FWList.create();
    }
    keyword = keyword.replaceAll("[\\p{Cntrl}]", "");
    if (keyword.isBlank()) {
      return FWList.create();
    }
    keyword = escapeLike(keyword.trim());
    Long loginUserId = SecurityContext.getUserId();
    if (request.getStartTime() != null && request.getEndTime() != null
        && !request.getStartTime().isBefore(request.getEndTime())) {
      return BizException.throwException("搜索时间范围不合法");
    }

    Long fromId = null;
    if (request.getFromUid() != null && !request.getFromUid().trim().isEmpty()) {
      UserRepositoryModel sender = userRepository.getUserByUid(request.getFromUid());
      if (sender == null) {
        return FWList.create();
      }
      fromId = sender.getId();
    }

    int limit = request.getLimit() > 0 ? request.getLimit() : 20;

    List<MessageModel> userRows = userMessageMapper.searchByKeyword(
        keyword, loginUserId, fromId, request.getStartTime(), request.getEndTime(), limit,
        SpaceContext.requireSpaceId());
    List<MessageModel> groupRows = groupMessageMapper.searchByKeyword(
        keyword, loginUserId, fromId, request.getStartTime(), request.getEndTime(), limit,
        SpaceContext.requireSpaceId());

    // 搜索结果也附带表情反应（按会话类型分别批量补，避免 USER/GROUP 消息 id 冲突）
    List<Message> userResults = toUserSearchResults(userRows, loginUserId);
    enrichReactionSummary(userResults, UserType.USER, loginUserId);
    List<Message> groupResults = toGroupSearchResults(groupRows);
    enrichReactionSummary(groupResults, UserType.GROUP, loginUserId);

    List<Message> results = new ArrayList<>();
    results.addAll(userResults);
    results.addAll(groupResults);
    results.sort(Comparator.comparing(Message::getTimestamp,
        Comparator.nullsLast(Comparator.reverseOrder())));
    return results.size() > limit ? results.subList(0, limit) : results;
  }

  /**
   * 将群聊消息映射为 Message 列表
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
   * 取以某消息 id 为中心的一段消息窗口（升序，含目标消息自身），用于搜索结果跳转定位。
   * 权限校验与 {@link #getMessageById(Long, UserType)} 一致。
   */
  public List<Message> getMessageContext(MessageContextRequest request) {
    Long id = request.getId();
    if (id == null) {
      return FWList.create();
    }
    UserType type = request.getType();
    int before = request.getBefore() != null && request.getBefore() > 0 ? request.getBefore() : 10;
    int after = request.getAfter() != null && request.getAfter() > 0 ? request.getAfter() : 10;
    int afterLimit = after + 1;
    Long loginUserId = SecurityContext.getUserId();

    if (type == UserType.GROUP) {
      MessageRepositoryModel m = groupMessageRepository.getMessageById(id);
      if (m == null) {
        return FWList.create();
      }
      GroupRepositoryParam groupParam = new GroupRepositoryParam();
      groupParam.setId(m.getToId());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
      if (FWList.isEmpty(groupList)) {
        return FWList.create();
      }
      UserGroupRepositoryParam ugParam = new UserGroupRepositoryParam();
      ugParam.setGroupId(m.getToId());
      boolean member = userGroupRepository.getUserGroupList(ugParam).stream()
          .anyMatch(ug -> ug.getUserId() != null && ug.getUserId().equals(loginUserId));
      if (!member) {
        return BizException.throwException("无权查看该消息");
      }
      GroupModel group = new GroupModel();
      BeanUtils.copyProperties(groupList.get(0), group);
      List<Message> contextMessages;
      if (m.getThreadId() != null) {
        contextMessages = toGroupMessages(
            groupMessageMapper.getThreadContextWindow(
                m.getToId(), loginUserId, m.getThreadId(), id, before, afterLimit,
                SpaceContext.requireSpaceId()),
            group);
      } else {
        contextMessages = toGroupMessages(
            groupMessageMapper.getContextWindow(m.getToId(), loginUserId, id, before, afterLimit,
                SpaceContext.requireSpaceId()),
            group);
        enrichThreadSummary(contextMessages, true);
      }
      maskRecalledContent(contextMessages, loginUserId);
      enrichReactionSummary(contextMessages, type, loginUserId);
      return contextMessages;
    }

    MessageRepositoryModel m = userMessageRepository.getMessageById(id);
    if (m == null) {
      return FWList.create();
    }
    if (!loginUserId.equals(m.getFromId()) && !loginUserId.equals(m.getToId())) {
      return BizException.throwException("无权查看该消息");
    }
    Long peerId = loginUserId.equals(m.getFromId()) ? m.getToId() : m.getFromId();
    List<UserRepositoryModel> users = userRepository.getUserListByIds(List.of(peerId));
    if (FWList.isEmpty(users)) {
      return FWList.create();
    }
    UserModel other = new UserModel();
    BeanUtils.copyProperties(users.get(0), other);
    List<Message> contextMessages;
    if (m.getThreadId() != null) {
      contextMessages = toUserMessages(
          userMessageMapper.getThreadContextWindow(
              loginUserId, m.getThreadId(), id, before, afterLimit, SpaceContext.requireSpaceId()),
          other);
    } else {
      contextMessages = toUserMessages(
          userMessageMapper.getContextWindow(loginUserId, peerId, id, before, afterLimit,
              SpaceContext.requireSpaceId()),
          other);
      enrichThreadSummary(contextMessages, false);
    }
    maskRecalledContent(contextMessages, loginUserId);
    enrichReactionSummary(contextMessages, type, loginUserId);
    return contextMessages;
  }

  /**
   * 他人撤回的消息只保留撤回状态，原内容不再下发；本人撤回保留内容，供「重新编辑」回填。
   */
  private void maskRecalledContent(List<Message> messages, Long viewerId) {
    if (FWList.isEmpty(messages) || viewerId == null) {
      return;
    }
    for (Message message : messages) {
      maskRecalledContent(message, viewerId);
    }
  }

  /** 单条版本，语义同 {@link #maskRecalledContent(List, Long)} */
  private void maskRecalledContent(Message message, Long viewerId) {
    if (message == null || viewerId == null
        || !MessageStatus.RECALLED.getValue().equals(message.getStatus())) {
      return;
    }
    MessageUserRef from = message.getFrom();
    if (from == null || viewerId.equals(from.getId())) {
      return;
    }
    message.setContent(FWList.create());
  }

  /**
   * 单聊搜索结果映射：from=发送者，to=会话对方（跨会话，不复用会话内的 toUserMessages）
   */
  private List<Message> toUserSearchResults(List<MessageModel> rows, Long loginUserId) {
    if (FWList.isEmpty(rows)) {
      return FWList.create();
    }
    Set<Long> ids = new HashSet<>();
    for (MessageModel m : rows) {
      ids.add(m.getFromId());
      ids.add(m.getToId());
    }
    Map<Long, UserRepositoryModel> userMap = userRepository.getUserListByIds(new ArrayList<>(ids)).stream()
        .collect(Collectors.toMap(UserRepositoryModel::getId, Function.identity()));
    return rows.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setContent(m.getContent());
      message.setSearchText(m.getSearchText());
      message.setThreadId(m.getThreadId());
      message.setStatus(m.getStatus());
      message.setRead(m.getRead());
      message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
      Long peerId = m.getFromId().equals(loginUserId) ? m.getToId() : m.getFromId();
      message.setFrom(MessageUserRef.of(userMap.get(m.getFromId())));
      message.setTo(MessageUserRef.of(userMap.get(peerId)));
      return message;
    }).collect(Collectors.toList());
  }

  /**
   * 群聊搜索结果映射：from=发送者，to=群
   */
  private List<Message> toGroupSearchResults(List<MessageModel> rows) {
    if (FWList.isEmpty(rows)) {
      return FWList.create();
    }
    Set<Long> senderIds = new HashSet<>();
    Set<Long> groupIds = new HashSet<>();
    for (MessageModel m : rows) {
      senderIds.add(m.getFromId());
      groupIds.add(m.getToId());
    }
    Map<Long, UserRepositoryModel> senderMap = userRepository.getUserListByIds(new ArrayList<>(senderIds)).stream()
        .collect(Collectors.toMap(UserRepositoryModel::getId, Function.identity()));
    Map<Long, GroupRepositoryModel> groupMap = new HashMap<>();
    for (Long gid : groupIds) {
      GroupRepositoryParam p = new GroupRepositoryParam();
      p.setId(gid);
      List<GroupRepositoryModel> gl = groupRepository.getGroupList(p);
      if (!FWList.isEmpty(gl)) {
        groupMap.put(gid, gl.get(0));
      }
    }
    return rows.stream().map(m -> {
      Message message = new Message();
      message.setId(m.getId());
      message.setContent(m.getContent());
      message.setSearchText(m.getSearchText());
      message.setThreadId(m.getThreadId());
      message.setStatus(m.getStatus());
      message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
      message.setFrom(MessageUserRef.of(senderMap.get(m.getFromId())));
      message.setTo(MessageUserRef.of(groupMap.get(m.getToId())));
      return message;
    }).collect(Collectors.toList());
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
    Long selfId = SecurityContext.getUserId();
    List<ReplyCountModel> replyCounts = group
        ? groupMessageRepository.getReplyCounts(rootIds, selfId)
        : userMessageRepository.getReplyCounts(rootIds, selfId);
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

  /**
   * 主会话/消息列消息批量附带表情反应摘要（reactions，含 mine 与标记用户），避免 N+1
   */
  void enrichReactionSummary(List<Message> messages, UserType chatType, Long userId) {
    if (FWList.isEmpty(messages)) {
      return;
    }
    List<Long> messageIds = messages.stream()
        .map(Message::getId)
        .filter(java.util.Objects::nonNull)
        .collect(Collectors.toList());
    if (messageIds.isEmpty()) {
      return;
    }
    List<MessageReactionModel> rows = messageReactionMapper.getReactions(messageIds, chatType,
        SpaceContext.requireSpaceId());
    Map<Long, Map<String, List<MessageReactionModel>>> rowMap = rows.stream()
        .collect(Collectors.groupingBy(
            MessageReactionModel::getMessageId,
            LinkedHashMap::new,
            Collectors.groupingBy(
                MessageReactionModel::getReaction,
                LinkedHashMap::new,
                Collectors.toList())));
    for (Message message : messages) {
      Map<String, List<MessageReactionModel>> reactions = rowMap.getOrDefault(
          message.getId(), Collections.emptyMap());
      message.setReactions(reactions.entrySet().stream()
          .map(entry -> {
            List<MessageReactionModel> list = entry.getValue();
            return new MessageReaction()
                .setReaction(entry.getKey())
                .setCount(list.size())
                .setMine(list.stream().anyMatch(r -> userId != null && userId.equals(r.getUserId())))
                .setUserNames(list.stream()
                    .map(MessageReactionModel::getNickname)
                    .filter(nickname -> nickname != null && !nickname.isBlank())
                    .collect(Collectors.toList()));
          })
          .collect(Collectors.toList()));
    }
  }

  /**
   * 给消息添加表情反应：校验表情在配置集内 + 越权校验，插入后广播最新状态
   *
   * @return 更新后的消息（含 reactions）
   */
  public Message addReaction(Long messageId, UserType type, String reaction) {
    if (FWString.isNullOrEmpty(reaction)) {
      return BizException.throwException("请选择有效的表情");
    }
    Message root = getMessageById(messageId, type);
    if (root == null) {
      return BizException.throwException("消息不存在");
    }
    Long selfId = SecurityContext.getUserId();
    MessageReactionModel model = new MessageReactionModel();
    model.setUserId(selfId);
    model.setChatType(type);
    model.setMessageId(messageId);
    model.setReaction(reaction);
    model.setCreatedUserId(selfId);
    model.setUpdatedUserId(selfId);
    model.setSpaceId(SpaceContext.requireSpaceId());
    messageReactionRepository.add(model);
    Message state = buildReactionState(messageId, type, selfId);
    broadcastReaction(type, root, reaction, state, true);
    return state;
  }

  /**
   * 移除登录用户对消息的表情反应：校验表情在配置集内 + 越权校验，删除后广播最新状态
   *
   * @return 更新后的消息（含 reactions）
   */
  public Message removeReaction(Long messageId, UserType type, String reaction) {
    if (FWString.isNullOrEmpty(reaction)) {
      return BizException.throwException("请选择有效的表情");
    }
    Message root = getMessageById(messageId, type);
    if (root == null) {
      return BizException.throwException("消息不存在");
    }
    Long selfId = SecurityContext.getUserId();
    messageReactionRepository.delete(selfId, type, messageId, reaction);
    Message state = buildReactionState(messageId, type, selfId);
    broadcastReaction(type, root, reaction, state, false);
    return state;
  }

  /** 计算单条消息的最新反应状态（reactions，含 mine） */
  private Message buildReactionState(Long messageId, UserType chatType, Long selfId) {
    Message message = new Message();
    message.setId(messageId);
    enrichReactionSummary(List.of(message), chatType, selfId);
    return message;
  }

  /** 广播表情反应变更给会话参与者（单聊双方 / 群全体成员） */
  private void broadcastReaction(UserType type, Message root, String reaction, Message state, boolean added) {
    List<String> uids = getReactionRecipientUids(type, root);
    if (FWList.isEmpty(uids)) {
      return;
    }
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.MESSAGE_REACTION.name());
    payload.put("messageId", state.getId());
    payload.put("chatType", type.name());
    payload.put("reaction", reaction);
    payload.put("reactions", state.getReactions());
    payload.put("actorUid", SecurityContext.getUserUid());
    payload.put("added", added);
    wsMessageSender.sendUserEvent(uids, payload);
  }

  /** 取表情反应广播的接收者 uid 列表（单聊双方 / 群全体成员） */
  private List<String> getReactionRecipientUids(UserType type, Message root) {
    if (type == UserType.GROUP) {
      Long groupId = root.getTo().getId();
      UserGroupRepositoryParam ugParam = new UserGroupRepositoryParam();
      ugParam.setGroupId(groupId);
      return userGroupRepository.getUserGroupList(ugParam).stream()
          .map(UserGroupRepositoryModel::getUserUid)
          .filter(java.util.Objects::nonNull)
          .toList();
    }
    List<String> uids = new ArrayList<>();
    if (root.getFrom() != null && root.getFrom().getUid() != null) {
      uids.add(root.getFrom().getUid());
    }
    if (root.getTo() != null && root.getTo().getUid() != null) {
      uids.add(root.getTo().getUid());
    }
    return uids;
  }

  /** Escape LIKE wildcards while keeping ordinary text searchable. */
  private String escapeLike(String value) {
    return value
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_");
  }

}
