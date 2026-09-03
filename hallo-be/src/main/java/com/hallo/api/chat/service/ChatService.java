package com.hallo.api.chat.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import com.hallo.api.ai.service.AiBotService;
import com.hallo.api.chat.dto.request.ChatMessage;
import com.hallo.api.chat.dto.request.ChatMessageRecallRequest;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.ChatEventType;
import com.hallo.api.common.enums.EventType;
import com.hallo.api.common.enums.MessageReadStatus;
import com.hallo.api.common.enums.MessageSegmentType;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.FileSegment;
import com.hallo.api.common.vo.ImageSegment;
import com.hallo.api.common.vo.MentionSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.cache.OnlineStatusCache;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.mapper.parameter.MessageRepositoryParam;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.thread.service.ThreadFollowService;
import com.hallo.fw.config.system.FileConfig;
import com.hallo.fw.context.OnlineUserContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;
import com.hallo.fw.util.FWLogUtil;
import com.hallo.fw.util.FWPath;

import lombok.RequiredArgsConstructor;

/**
 * 聊天业务服务
 *
 * @author shenshijia
 * @date 2026/07/30
 */
@Service
@RequiredArgsConstructor
public class ChatService {

  private final WsMessageSender wsMessageSender;
  private final OnlineStatusCache onlineStatusCache;
  private final OnlineUserContext loginUserContext;

  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;

  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserRepository userRepository;

  private final FileRepository fileRepository;
  private final FileConfig fileConfig;

  private final ThreadFollowService threadFollowService;

  private final AiBotService aiBotService;

  // STOMP sessionId → userUid 映射（用于断线时识别用户）
  private final ConcurrentHashMap<String, String> sessionUserMap = new ConcurrentHashMap<>();

  /**
   * 发送消息
   *
   * @param message
   */
  public void sendMessage(Message message) {
    // 发送端只上送 id/uid/type，昵称/头像由后端按缓存/DB 补齐（不信任前端值）
    enrichFromTo(message);

    // 保存消息到数据库
    save(message);

    // 异步触发 AI 机器人回复：先同步预判是否涉及机器人（纯内存），非机器人消息不派发异步任务。
    // 放在推送分支之前，保证线程内回复（threadId != null）同样能触发，不提前 return 绕开
    if (aiBotService.involvesBot(message)) {
      aiBotService.triggerReplyAsync(message);
    }

    // 发送给自己（更新消息ID，更新状态）
    wsMessageSender.sendMessageToUser(message.getFrom().getUid(), message);

    // 消息列回复（非广播）：推送给会话全体成员（群聊全群 / 单聊对端，排除发送者）。
    // 会话内每个人都需要收到回复以更新主消息上的回复数；是否弹通知/亮红点由接收端
    // 按消息副本上的 follow 标记（是否关注）与自身浏览状态自决
    boolean isReply = message.getThreadId() != null;
    if (isReply && !Boolean.TRUE.equals(message.getBroadcast())) {
      pushThreadReply(message);
      return;
    }

    // 根消息 / 广播回复：发送给整个会话（群聊全群成员 / 单聊对端）
    if (message.getTo().getType() == UserType.GROUP) {
      String groupUid = message.getTo().getUid();
      List<String> userUids = getGroupUserUids(groupUid);
      for (String userUid : userUids) {
        // 不重复发给自己
        if (!userUid.equals(message.getFrom().getUid())) {
          wsMessageSender.sendMessageToUser(userUid, message);
        }
      }
    } else {
      // 单聊：发送给对方
      wsMessageSender.sendMessageToUser(message.getTo().getUid(), message);
    }
  }

  /**
   * 消息列回复（非广播）的推送：会话全体成员（群聊全群成员 / 单聊对端，排除发送者本人）。
   * 关注者集合只用于给各接收者的消息副本打 follow 标记（关注才弹桌面通知），不参与受众筛选。
   */
  private void pushThreadReply(Message message) {
    String chatType = message.getTo().getType().name();
    Set<Long> followerIds = new HashSet<>(
        threadFollowService.getFollowerUserIds(chatType, message.getThreadId()));
    List<UserRepositoryModel> recipients = collectConversationMembers(message);
    for (UserRepositoryModel user : recipients) {
      if (user.getId().equals(message.getFrom().getId())) {
        continue;
      }
      Message copy = copyMessage(message);
      copy.setFollow(followerIds.contains(user.getId()));
      wsMessageSender.sendMessageToUser(user.getUid(), copy);
    }
  }

  /** 会话成员（群聊全群成员 / 单聊对端），用于回复推送受众 */
  private List<UserRepositoryModel> collectConversationMembers(Message message) {
    if (message.getTo().getType() == UserType.GROUP) {
      GroupRepositoryParam groupParam = new GroupRepositoryParam();
      groupParam.setUid(message.getTo().getUid());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
      if (FWList.isEmpty(groupList)) {
        return Collections.emptyList();
      }
      List<Long> userIds = userGroupRepository.getUserGroupList(groupList.get(0).getId()).stream()
          .map(UserGroupRepositoryModel::getUserId)
          .collect(Collectors.toList());
      if (FWList.isEmpty(userIds)) {
        return Collections.emptyList();
      }
      return userRepository.getUserListByIds(userIds);
    }
    UserRepositoryModel peer = userRepository.getUserByUid(message.getTo().getUid());
    return peer != null ? List.of(peer) : Collections.emptyList();
  }

  /** 浅拷贝消息：各接收者的 follow 标记互不干扰（发送者回显与历史消息不带 follow） */
  private Message copyMessage(Message source) {
    Message copy = new Message();
    copy.setId(source.getId());
    copy.setUid(source.getUid());
    copy.setFrom(source.getFrom());
    copy.setTo(source.getTo());
    copy.setContent(source.getContent());
    copy.setThreadId(source.getThreadId());
    copy.setBroadcast(source.getBroadcast());
    copy.setStatus(source.getStatus());
    copy.setRead(source.getRead());
    copy.setTimestamp(source.getTimestamp());
    copy.setReplyCount(source.getReplyCount());
    copy.setThreadParticipants(source.getThreadParticipants());
    return copy;
  }

  /**
   * 补齐 from/to 的展示字段（发送与撤回路径共用）：
   * <ul>
   * <li>from：发送者昵称+头像（聊天气泡/通知图标/通知正文用），走用户缓存</li>
   * <li>to（群聊）：群名（群通知标题用），查一次群表</li>
   * <li>to（单聊）：前端只读 uid/type，无需补齐</li>
   * </ul>
   */
  private void enrichFromTo(Message message) {
    if (message.getFrom() != null) {
      User sender = loginUserContext.getUser(message.getFrom().getUid());
      if (sender != null) {
        message.setFrom(MessageUserRef.of(sender));
      }
    }
    if (message.getTo() != null && message.getTo().getType() == UserType.GROUP) {
      GroupRepositoryParam groupParam = new GroupRepositoryParam();
      groupParam.setUid(message.getTo().getUid());
      List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
      if (!FWList.isEmpty(groupList)) {
        message.getTo().setNickname(groupList.get(0).getName());
      }
    }
  }

  /**
   * 处理消息已读通知
   *
   * @param chatMessage
   */
  public void markAsRead(ChatMessage chatMessage) {
    if (chatMessage.getType() != ChatEventType.READ) {
      return;
    }
    if (UserType.USER.getValue().equals(chatMessage.getTargetType())) {
      // 单聊
      markUserMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
    } else {
      // 群聊
      if (chatMessage.getLastReadMessageId() != null && chatMessage.getLastReadMessageId() > 0) {
        markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId(),
            chatMessage.getLastReadMessageId());
      } else {
        markGroupMessageAsRead(chatMessage.getFromId(), chatMessage.getToId());
      }
    }
  }

  // ==================== 消息保存 ====================

  /**
   * 保存消息（持久化前从文件表查 url 写入 segment，存入 JSON）
   *
   * @param message
   */
  public void save(Message message) {
    List<MessageSegment> segments = message.getContent();
    if (FWList.isEmpty(segments)) {
      segments = FWList.create();
    }

    // 发消息时查一次文件表，把 url 写进 segment（后续持久化到 JSON）
    enrichFileInfo(message);

    MessageRepositoryModel m = new MessageRepositoryModel()
        .setFromId(message.getFrom().getId())
        .setToId(message.getTo().getId())
        .setContent(segments)
        .setThreadId(message.getThreadId())
        .setStatus(message.getStatus() != null ? message.getStatus() : 0)
        .setRead(MessageReadStatus.UNREAD.getValue())
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(message.getFrom().getId())
        .setUpdatedUserId(message.getFrom().getId());
    if (message.getTo().getType() == UserType.GROUP) {
      groupMessageRepository.add(m);
      // 发送者自己默认已读
      groupMessageRepository.addLastRead(m.getToId(), m.getFromId(), m.getId());
    } else {
      userMessageRepository.add(m);
    }
    // 自动关注：仅当发送回复时，回复者、被回复者（根消息作者）、被 @ 的人、以及 @所有人 时的
    // 会话全体成员都关注所属消息列。目标用 Set 去重后统一写入，避免同一用户重复写库
    if (message.getThreadId() != null) {
      Long threadId = message.getThreadId();
      String chatType = message.getTo().getType().name();
      Set<Long> followTargets = new HashSet<>();
      followTargets.add(m.getFromId()); // 回复者
      MessageRepositoryModel rootMsg = message.getTo().getType() == UserType.GROUP
          ? groupMessageRepository.getMessageById(threadId)
          : userMessageRepository.getMessageById(threadId);
      if (rootMsg != null) {
        followTargets.add(rootMsg.getFromId()); // 被回复者（根消息作者）
      }
      // @所有人：会话全体成员都关注（持久订阅，后续该消息列回复都会通知全员），
      // 全员已覆盖被 @ 的人，无需再逐个循环
      boolean mentionsAll = segments.stream()
          .anyMatch(seg -> seg.getType() == MessageSegmentType.MENTION_ALL);
      if (mentionsAll) {
        for (UserRepositoryModel member : collectConversationMembers(message)) {
          followTargets.add(member.getId());
        }
      } else {
        // 被 @ 的人逐个关注
        for (MessageSegment seg : segments) {
          if (seg instanceof MentionSegment) {
            String uid = ((MentionSegment) seg).getUserUid();
            if (uid != null && !uid.isEmpty()) {
              UserRepositoryModel mentioned = userRepository.getUserByUid(uid);
              if (mentioned != null) {
                followTargets.add(mentioned.getId());
              }
            }
          }
        }
      }
      for (Long userId : followTargets) {
        threadFollowService.autoFollowOnSend(userId, chatType, threadId);
      }
    }
    // 更新消息ID，并用服务器时间覆盖前端时间戳
    message.setId(m.getId());
    message.setTimestamp(FWDate.toEpochMs(m.getTimestamp()));
  }

  // ==================== 文件信息补充 ====================

  /**
   * 从文件表查询 url 写入 segment（仅发消息时调用，持久化到 JSON）
   * 幂等：如果 segment 已有 url，跳过。
   */
  private void enrichFileInfo(Message message) {
    if (message.getContent() == null) {
      return;
    }

    List<String> fileUids = collectFileUids(message.getContent());
    if (fileUids.isEmpty()) {
      return;
    }

    List<FileRepositoryModel> fileModels = fileRepository.getByUids(fileUids);
    if (fileModels.isEmpty()) {
      return;
    }
    Map<String, FileRepositoryModel> uidToModel = fileModels.stream()
        .collect(Collectors.toMap(FileRepositoryModel::getUid, fm -> fm));

    String urlPrefix = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix());
    for (MessageSegment seg : message.getContent()) {
      if (seg instanceof ImageSegment img) {
        if (img.getUrl() != null)
          continue; // 已有快照，跳过
        FileRepositoryModel fm = uidToModel.get(img.getFileUid());
        if (fm != null) {
          img.setUrl(urlPrefix + fm.getRelativePath().replace("\\", "/"));
          if (img.getFileName() == null)
            img.setFileName(fm.getFileName());
          if (img.getFileSize() == null)
            img.setFileSize(fm.getFileSize());
          if (img.getMimeType() == null)
            img.setMimeType(fm.getMimeType());
        }
      } else if (seg instanceof FileSegment file) {
        if (file.getUrl() != null)
          continue;
        FileRepositoryModel fm = uidToModel.get(file.getFileUid());
        if (fm != null) {
          file.setUrl(urlPrefix + fm.getRelativePath().replace("\\", "/"));
          if (file.getFileName() == null)
            file.setFileName(fm.getFileName());
          if (file.getFileSize() == null)
            file.setFileSize(fm.getFileSize());
          if (file.getMimeType() == null)
            file.setMimeType(fm.getMimeType());
        }
      }
    }
  }

  /**
   * 从 segments 中提取所有 fileUid（ImageSegment / FileSegment 类型）
   */
  private static List<String> collectFileUids(List<MessageSegment> segments) {
    if (segments == null)
      return Collections.emptyList();
    List<String> result = new ArrayList<>();
    for (MessageSegment s : segments) {
      if (s instanceof ImageSegment img) {
        if (img.getFileUid() != null && !img.getFileUid().isEmpty()) {
          result.add(img.getFileUid());
        }
      } else if (s instanceof FileSegment file) {
        if (file.getFileUid() != null && !file.getFileUid().isEmpty()) {
          result.add(file.getFileUid());
        }
      }
    }
    return result;
  }

  // ==================== 群成员查询 ====================

  /**
   * 获取群成员uid列表
   *
   * @param groupUid
   * @return
   */
  public List<String> getGroupUserUids(String groupUid) {
    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      return BizException.throwException("指定群组不存在:{}", groupUid);
    }

    Long groupId = groupList.get(0).getId();
    List<Long> userIds = userGroupRepository.getUserGroupList(groupId).stream()
        .map(UserGroupRepositoryModel::getUserId)
        .collect(Collectors.toList());
    if (FWList.isEmpty(userIds)) {
      return Collections.emptyList();
    }
    return userRepository.getUserListByIds(userIds).stream()
        .map(UserRepositoryModel::getUid)
        .collect(Collectors.toList());
  }

  // ==================== 已读标记 ====================

  /**
   * 标记单聊消息已读
   *
   * @param fromUid
   * @param toUid
   */
  public void markUserMessageAsRead(String fromUid, String toUid) {
    if (fromUid == null || toUid == null) {
      return;
    }

    UserRepositoryModel fromUser = userRepository.getUserByUid(fromUid);
    if (fromUser == null) {
      BizException.throwException("指定用户不存在:{}", fromUid);
    }

    UserRepositoryModel toUser = userRepository.getUserByUid(toUid);
    if (toUser == null) {
      BizException.throwException("指定用户不存在:{}", toUid);
    }

    MessageRepositoryParam param = new MessageRepositoryParam();
    param.setFrom(fromUser.getId());
    param.setTo(toUser.getId());
    param.setRead(MessageReadStatus.READ.getValue());
    userMessageRepository.update(param);
  }

  /**
   * 标记群聊消息已读（标记到最新消息）
   *
   * @param groupUid
   * @param userUid
   */
  public void markGroupMessageAsRead(String groupUid, String userUid) {
    if (groupUid == null || userUid == null) {
      return;
    }

    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }

    Long maxMessageId = groupMessageRepository.getMaxMessageId(groupList.get(0).getId());
    if (maxMessageId != null && maxMessageId > 0) {
      markGroupMessageAsRead(groupUid, userUid, maxMessageId);
    }
  }

  /**
   * 更新用户在某群聊中的最后已读消息
   *
   * @param groupUid
   * @param userUid
   * @param lastReadMessageId
   */
  public void markGroupMessageAsRead(String groupUid, String userUid, Long lastReadMessageId) {
    if (groupUid == null || userUid == null || lastReadMessageId == null) {
      return;
    }

    GroupRepositoryParam groupParam = new GroupRepositoryParam();
    groupParam.setUid(groupUid);
    List<GroupRepositoryModel> groupList = groupRepository.getGroupList(groupParam);
    if (FWList.isEmpty(groupList)) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }

    UserRepositoryModel user = userRepository.getUserByUid(userUid);
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", userUid);
    }

    groupMessageRepository.addLastRead(groupList.get(0).getId(), user.getId(), lastReadMessageId);
  }

  /**
   * 撤回消息（仅发送者本人可撤回）
   *
   * @param request 撤回请求
   * @return 撤回后的消息（status=RECALLED），用于 WebSocket 广播
   */
  public Message recallMessage(ChatMessageRecallRequest request) {
    UserRepositoryModel fromUser = userRepository.getUserByUid(request.getFromUid());
    if (fromUser == null) {
      BizException.throwException("发送者不存在:{}", request.getFromUid());
    }
    Long currentUserId = fromUser.getId();

    MessageRepositoryParam param = new MessageRepositoryParam();
    param.setId(request.getMessageId());
    param.setFrom(currentUserId);
    param.setStatus(MessageStatus.RECALLED.getValue());
    // 撤回消息列回复时，通知消息带上 threadId（消息列上下文）；撤回不改动未读，
    // 也不实时调整前台回复数（刷新后由服务端计数 c_status=0 口径校准）
    MessageRepositoryModel origin = request.getType() == UserType.GROUP
        ? groupMessageRepository.getMessageById(request.getMessageId())
        : userMessageRepository.getMessageById(request.getMessageId());
    int affected;
    if (request.getType() == UserType.GROUP) {
      affected = groupMessageRepository.update(param);
    } else {
      affected = userMessageRepository.update(param);
    }
    if (affected == 0) {
      BizException.throwException("撤回失败：消息不存在或非本人发送");
    }

    // 构造通知消息，用于 WebSocket 推送给双方
    Message recalled = new Message();
    recalled.setId(request.getMessageId());
    recalled.setStatus(MessageStatus.RECALLED.getValue());
    recalled.setFrom(new MessageUserRef()
        .setId(fromUser.getId())
        .setUid(fromUser.getUid())
        .setNickname(fromUser.getNickname())
        .setAvatar(fromUser.getAvatar())
        .setType(UserType.USER));
    // 填充 to.uid 用于 WebSocket 路由
    MessageUserRef to = new MessageUserRef();
    to.setUid(request.getPeerUid());
    to.setType(request.getType());
    recalled.setTo(to);
    if (origin != null && origin.getThreadId() != null) {
      recalled.setThreadId(origin.getThreadId());
    }
    // 与发送路径一致：补齐 to（群聊补群名），撤回通知标题才显示真实群名而非"群聊"
    enrichFromTo(recalled);
    return recalled;
  }

  // ==================== 上下线管理 ====================

  /**
   * 上线处理：记录 session、设置在线、广播状态
   */
  public void online(String userUid, String sessionId) {
    // 记录 sessionId → userUid 映射
    if (sessionId != null) {
      sessionUserMap.put(sessionId, userUid);
    }

    // 设置 JVM 在线状态
    onlineStatusCache.setOnline(userUid);

    // 广播上线事件给所有好友和群成员
    broadcastStatusChange(userUid, EventType.USER_ONLINE);
  }

  /**
   * 监听 WebSocket 断线事件，自动设置离线状态并广播
   */
  @EventListener
  public void handleDisconnect(SessionDisconnectEvent event) {
    String sessionId = event.getSessionId();
    String userUid = sessionUserMap.remove(sessionId);
    if (userUid == null) {
      return;
    }

    // 检查该用户是否还有其他活跃 session
    if (sessionUserMap.containsValue(userUid)) {
      return; // 多端登录，不设离线
    }

    // 设置 JVM 离线状态
    onlineStatusCache.setOffline(userUid);

    // 广播离线事件给所有好友和群成员
    broadcastStatusChange(userUid, EventType.USER_OFFLINE);
  }

  /**
   * 广播用户状态变更事件给所有好友和群成员
   */
  private void broadcastStatusChange(String userUid, EventType eventType) {
    var user = userRepository.getUserByUid(userUid);
    if (user == null)
      return;

    // 收集所有需要通知的 UID（好友 + 群成员）
    Set<String> recipientUids = new LinkedHashSet<>();

    // 好友
    List<String> friendUids = userRepository.getFriendUids(user.getId());
    if (friendUids != null) {
      recipientUids.addAll(friendUids);
    }

    // 同群成员
    List<String> groupMemberUids = userGroupRepository.getGroupMemberUids(user.getId());
    if (groupMemberUids != null) {
      recipientUids.addAll(groupMemberUids);
    }

    if (recipientUids.isEmpty()) {
      return;
    }

    Map<String, String> payload = Map.of(
        "eventType", eventType.name(),
        "userUid", userUid);

    for (String recipientUid : recipientUids) {
      try {
        wsMessageSender.sendEventToUser(recipientUid, payload);
      } catch (Exception e) {
        FWLogUtil.warn("广播状态变更失败: userUid=%s, recipientUid=%s", userUid, recipientUid, e);
      }
    }
  }

}
