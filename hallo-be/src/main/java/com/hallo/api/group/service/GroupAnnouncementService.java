package com.hallo.api.group.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.AnnouncementSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.group.dto.request.CreateGroupAnnouncementRequest;
import com.hallo.api.group.dto.request.UpdateGroupAnnouncementRequest;
import com.hallo.api.group.dto.response.GroupAnnouncementReadStatusResponse;
import com.hallo.api.group.dto.response.GroupAnnouncementReadUserResponse;
import com.hallo.api.group.dto.response.GroupAnnouncementResponse;
import com.hallo.api.group.mapper.GroupAnnouncementMapper;
import com.hallo.api.group.mapper.GroupUserMapper;
import com.hallo.api.group.mapper.model.GroupAnnouncementModel;
import com.hallo.api.group.mapper.model.GroupAnnouncementReadModel;
import com.hallo.api.group.mapper.model.GroupUserModel;
import com.hallo.api.group.mapper.parameter.GroupAnnouncementQueryParam;
import com.hallo.api.group.mapper.parameter.GroupAnnouncementReadParam;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.user.dto.GroupMessageInfo;
import com.hallo.api.user.mapper.GroupMessageInfoMapper;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GroupAnnouncementService {
  private final GroupRepository groupRepository;
  private final GroupAnnouncementMapper announcementMapper;
  private final GroupUserMapper groupUserMapper;
  private final GroupMessageRepository groupMessageRepository;
  private final GroupMessageInfoMapper groupMessageInfoMapper;
  private final WsMessageSender wsMessageSender;

  /**
   * 根据uid查询群组及判断群组是否存在
   *
   * @param groupUid
   * @return
   */
  private GroupRepositoryModel getGroup(String groupUid) {
    GroupRepositoryParam param = new GroupRepositoryParam();
    param.setUid(groupUid);
    List<GroupRepositoryModel> groups = groupRepository.getGroupList(param);
    if (FWList.isEmpty(groups)) {
      BizException.throwException("指定群组不存在:{}", groupUid);
    }
    return groups.get(0);
  }

  /**
   * 查询群公告列表
   *
   * @param groupUid
   * @return
   */
  public List<GroupAnnouncementResponse> getAnnouncements(String groupUid) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    List<GroupAnnouncementModel> models = announcementMapper
        .getAnnouncements(GroupAnnouncementQueryParam.ofGroup(group.getId(), SecurityContext.getUserId(),
            SpaceContext.requireSpaceId(), false));
    return models.stream().map(this::toGroupAnnouncementResponse).toList();
  }

  /**
   * 查询未读群公告
   *
   * @param groupUid
   * @return
   */
  public List<GroupAnnouncementResponse> getUnreadAnnouncements(String groupUid) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询未读群公告
    List<GroupAnnouncementModel> models = announcementMapper
        .getAnnouncements(GroupAnnouncementQueryParam.ofGroup(group.getId(), SecurityContext.getUserId(),
            SpaceContext.requireSpaceId(), true));
    return models.stream().map(this::toGroupAnnouncementResponse).toList();
  }

  /**
   * 创建群公告
   *
   * @param groupUid
   * @param content
   * @return
   */
  @Transactional(rollbackFor = Exception.class)
  public GroupAnnouncementResponse createAnnouncement(String groupUid, CreateGroupAnnouncementRequest request) {
    if (request.getContent() == null || request.getContent().trim().isEmpty()) {
      BizException.throwException("公告内容不能为空");
    }

    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 创建群公告
    GroupAnnouncementModel announcement = new GroupAnnouncementModel();
    announcement.setGroupId(group.getId());
    announcement.setContent(request.getContent().trim());
    announcement.setCreatedUserId(SecurityContext.getUserId());
    announcement.setUpdatedUserId(SecurityContext.getUserId());
    announcement.setSpaceId(SpaceContext.requireSpaceId());
    announcementMapper.add(announcement);

    // 创建者自动已读
    announcementMapper.addRead(GroupAnnouncementReadParam.of(group.getId(), announcement.getId(),
        SecurityContext.getUserId(), SpaceContext.requireSpaceId()));
    markBotMembersAsRead(group.getId(), announcement.getId());

    // 查询刚创建的群公告
    GroupAnnouncementModel model = findAnnouncement(group.getId(), announcement.getId(),
        SecurityContext.getUserId());

    // 落库一条群公告消息进群消息流，并广播给所有群成员
    broadcastAnnouncementMessage(group, model);

    // 推送群公告创建事件给群内其他成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.ANNOUNCEMENT_CREATED.name());
    payload.put("groupUid", group.getUid());
    payload.put("announcementId", model.getId());
    broadcastAnnouncementEvent(payload, group.getId(), SecurityContext.getUserId());

    return toGroupAnnouncementResponse(model);
  }

  /**
   * 更新群公告
   *
   * @param groupUid
   * @param announcementId
   * @param content
   */
  @Transactional(rollbackFor = Exception.class)
  public void updateAnnouncement(String groupUid, Long announcementId, UpdateGroupAnnouncementRequest request) {
    if (request.getContent() == null || request.getContent().trim().isEmpty()) {
      BizException.throwException("公告内容不能为空");
    }

    // 判断当前群组是否存在
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcementModel = findAnnouncement(group.getId(), announcementId,
        SecurityContext.getUserId());
    if (announcementModel == null) {
      BizException.throwException("公告不存在");
    }
    if (!announcementModel.getCreatedUserId().equals(SecurityContext.getUserId())) {
      BizException.throwException("只能编辑自己的公告");
    }

    // 更新群公告
    announcementMapper.updateContent(announcementId, request.getContent().trim(), SecurityContext.getUserId(),
        SpaceContext.requireSpaceId());

    // 删除已读记录
    announcementMapper.deleteReadByAnnouncementId(announcementId, SpaceContext.requireSpaceId());

    // 创建者自动已读
    announcementMapper.addRead(GroupAnnouncementReadParam.of(group.getId(), announcementId,
        SecurityContext.getUserId(), SpaceContext.requireSpaceId()));
    markBotMembersAsRead(group.getId(), announcementId);

    // 同步内容为更新后的值，避免推送事件携带修改前的旧内容
    announcementModel.setContent(request.getContent().trim());

    // 旧公告消息标记为已删除（卡片置灰显示「公告已删除」）
    Long oldMessageId = markAnnouncementMessageDeleted(group.getId(), announcementId);

    // 以最新内容新发一条公告消息进群消息流，并广播给所有群成员
    broadcastAnnouncementMessage(group, announcementModel);

    // 推送群公告更新事件给所有群成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.ANNOUNCEMENT_UPDATED.name());
    payload.put("groupUid", group.getUid());
    payload.put("announcementId", announcementModel.getId());
    if (oldMessageId != null) {
      payload.put("oldMessageId", oldMessageId);
    }
    broadcastAnnouncementEvent(payload, group.getId(), null);
  }

  /**
   * 删除群公告
   *
   * @param groupUid
   * @param announcementId
   */
  @Transactional(rollbackFor = Exception.class)
  public void deleteAnnouncement(String groupUid, Long announcementId) {
    // 判断当前群组是否存在
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcementModel = findAnnouncement(group.getId(), announcementId,
        SecurityContext.getUserId());
    if (announcementModel == null) {
      BizException.throwException("公告不存在");
    }
    if (!announcementModel.getCreatedUserId().equals(SecurityContext.getUserId())) {
      BizException.throwException("只能删除自己的公告");
    }

    // 删除已读记录
    announcementMapper.deleteReadByAnnouncementId(announcementId, SpaceContext.requireSpaceId());

    // 删除群公告
    announcementMapper.delete(announcementId, SpaceContext.requireSpaceId());

    // 群公告消息标记为已删除（卡片置灰显示「公告已删除」）
    markAnnouncementMessageDeleted(group.getId(), announcementId);

    // 推送群公告删除事件给所有群成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.ANNOUNCEMENT_DELETED.name());
    payload.put("groupUid", group.getUid());
    payload.put("announcementId", announcementId);
    broadcastAnnouncementEvent(payload, group.getId(), null);
  }

  /**
   * 公告删除/重新编辑后，对应（最新一条）公告消息卡片置灰并且底部显示「公告已删除」
   *
   * @param groupId
   * @param announcementId
   * @return
   */
  private Long markAnnouncementMessageDeleted(Long groupId, Long announcementId) {
    // 查群消息表中该公告对应的最新消息ID
    Long messageId = groupMessageRepository.getAnnouncementMessageId(groupId, announcementId);
    if (messageId == null) {
      return null;
    }

    // 查消息完整内容
    MessageRepositoryModel messageModel = groupMessageRepository.getMessageById(messageId);
    if (messageModel == null || messageModel.getContent() == null) {
      return null;
    }

    // 标记消息内容的deleted=1
    boolean changed = false;
    for (MessageSegment segment : messageModel.getContent()) {
      if (segment instanceof AnnouncementSegment annSegment
          && annSegment.getAnnouncementId() != null
          && annSegment.getAnnouncementId().equals(announcementId)) {
        annSegment.setDeleted(1);
        changed = true;
      }
    }

    // 更新消息内容
    if (changed) {
      groupMessageRepository.updateContent(messageId, messageModel.getContent(),
          SecurityContext.getUserId());
    }

    return messageId;
  }

  /**
   * 标记群公告为已读
   *
   * @param groupUid
   * @param announcementId
   */
  @Transactional(rollbackFor = Exception.class)
  public void markAsRead(String groupUid, Long announcementId) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);
    Long loginUserId = SecurityContext.getUserId();

    int added = announcementMapper.addRead(GroupAnnouncementReadParam.of(group.getId(), announcementId,
        loginUserId, SpaceContext.requireSpaceId()));
    if (added > 0) {
      // 推送公告已读事件给公告创建者
      GroupAnnouncementModel model = findAnnouncement(group.getId(), announcementId, loginUserId);
      if (model != null && !model.getCreatedUserId().equals(loginUserId)) {
        sendAnnouncementReadEvent(group.getUid(), model);
      }
    }
  }

  /**
   * 标记全部群公告为已读
   *
   * @param groupUid
   */
  @Transactional(rollbackFor = Exception.class)
  public void markAllAsRead(String groupUid) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);
    Long loginUserId = SecurityContext.getUserId();

    // 查询该用户在本群的未读公告 ID
    List<Long> unreadIds = announcementMapper
        .getAnnouncements(GroupAnnouncementQueryParam.ofGroup(group.getId(), loginUserId,
            SpaceContext.requireSpaceId(), true))
        .stream()
        .map(GroupAnnouncementModel::getId).toList();

    // 当前用户已读全部群公告
    announcementMapper.addRead(GroupAnnouncementReadParam.of(group.getId(), null, loginUserId,
        SpaceContext.requireSpaceId()));

    // 推送公告已读事件给公告创建者
    if (!unreadIds.isEmpty()) {
      Set<Long> changedIds = new HashSet<>(unreadIds);
      List<GroupAnnouncementModel> models = announcementMapper
          .getAnnouncements(GroupAnnouncementQueryParam.ofGroup(group.getId(), loginUserId,
              SpaceContext.requireSpaceId(), false));
      for (GroupAnnouncementModel model : models) {
        if (changedIds.contains(model.getId()) && !model.getCreatedUserId().equals(loginUserId)) {
          sendAnnouncementReadEvent(group.getUid(), model);
        }
      }
    }
  }

  /**
   * 切换群公告置顶状态
   *
   * @param groupUid
   * @param announcementId
   */
  @Transactional(rollbackFor = Exception.class)
  public void togglePin(String groupUid, Long announcementId) {
    // 判断当前群组是否存在
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcementModel = findAnnouncement(group.getId(), announcementId,
        SecurityContext.getUserId());
    if (announcementModel == null) {
      BizException.throwException("公告不存在");
    }
    if (!announcementModel.getCreatedUserId().equals(SecurityContext.getUserId())) {
      BizException.throwException("只能置顶自己的公告");
    }

    // 更新群公告置顶状态
    announcementMapper.togglePin(announcementId, SpaceContext.requireSpaceId());

    // 重新查询，获取置顶后的新状态
    announcementModel = findAnnouncement(group.getId(), announcementId, SecurityContext.getUserId());

    // 推送群公告置顶事件给群内其他成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.ANNOUNCEMENT_PINNED.name());
    payload.put("groupUid", groupUid);
    payload.put("announcementId", announcementModel.getId());
    payload.put("pinned", announcementModel.getPinned());
    broadcastAnnouncementEvent(payload, announcementModel.getGroupId(), SecurityContext.getUserId());
  }

  /**
   * 查询群公告已读状态
   *
   * @param groupUid
   * @param announcementId
   * @return
   */
  public GroupAnnouncementReadStatusResponse getReadStatus(String groupUid, Long announcementId) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcement = findAnnouncement(group.getId(), announcementId,
        SecurityContext.getUserId());
    if (announcement == null) {
      BizException.throwException("公告不存在");
    }

    // 查询群公告已读状态
    List<GroupAnnouncementReadModel> allUsers = announcementMapper.getReadStatusByAnnouncementId(group.getId(),
        announcementId, SpaceContext.requireSpaceId());

    List<GroupAnnouncementReadUserResponse> readUsers = new ArrayList<>();
    List<GroupAnnouncementReadUserResponse> unreadUsers = new ArrayList<>();
    for (GroupAnnouncementReadModel user : allUsers) {
      if (user.getReadTime() != null) {
        readUsers.add(toGroupAnnouncementReadUserResponse(user));
      } else {
        unreadUsers.add(toGroupAnnouncementReadUserResponse(user));
      }
    }

    GroupAnnouncementReadStatusResponse response = new GroupAnnouncementReadStatusResponse();
    response.setTotalUsers(allUsers.size());
    response.setReadCount(readUsers.size());
    response.setUnreadCount(unreadUsers.size());
    response.setReadUsers(readUsers);
    response.setUnreadUsers(unreadUsers);
    return response;
  }

  /**
   * 删除用户在群内所有公告的已读记录（成员被移除/退群时调用）
   *
   * @param groupId
   * @param userId
   */
  public void deleteReadsByUserInGroup(Long groupId, Long userId) {
    announcementMapper.deleteReadByUserInGroup(groupId, userId, SpaceContext.requireSpaceId());
  }

  /**
   * 将用户在群内全部公告标记为已读（新成员入群时调用）
   *
   * @param groupId
   * @param userId
   */
  public void markAllReadsForUser(Long groupId, Long userId) {
    announcementMapper.addRead(GroupAnnouncementReadParam.of(groupId, null, userId,
        SpaceContext.requireSpaceId()));
  }

  private void markBotMembersAsRead(Long groupId, Long announcementId) {
    Long spaceId = SpaceContext.requireSpaceId();
    groupUserMapper.getUsersByGroupId(groupId, spaceId).stream()
        .filter(user -> HalloConstants.SYSTEM_BOT_ACCOUNT.equals(user.getAccount()))
        .forEach(user -> announcementMapper.addRead(GroupAnnouncementReadParam.of(groupId, announcementId,
            user.getId(), spaceId)));
  }

  private GroupAnnouncementModel findAnnouncement(Long groupId, Long announcementId, Long userId) {
    List<GroupAnnouncementModel> models = announcementMapper
        .getAnnouncements(GroupAnnouncementQueryParam.ofAnnouncement(groupId, announcementId, userId,
            SpaceContext.requireSpaceId()));
    return models.isEmpty() ? null : models.get(0);
  }

  private GroupAnnouncementReadUserResponse toGroupAnnouncementReadUserResponse(GroupAnnouncementReadModel model) {
    GroupAnnouncementReadUserResponse response = new GroupAnnouncementReadUserResponse();
    response.setUid(model.getUid());
    response.setNickname(model.getNickname());
    response.setAvatar(model.getAvatar());
    response.setReadTime(model.getReadTime());
    return response;
  }

  private GroupAnnouncementResponse toGroupAnnouncementResponse(GroupAnnouncementModel model) {
    GroupAnnouncementResponse response = new GroupAnnouncementResponse();
    response.setId(model.getId());
    response.setContent(model.getContent());
    response.setPinned(model.getPinned());
    response.setCreatedUserUid(model.getCreatedUserUid());
    response.setCreatedUserNickname(model.getCreatedUserNickname());
    response.setCreatedUserAvatar(model.getCreatedUserAvatar());
    response.setUpdatedTime(model.getUpdatedTime());
    response.setRead(model.getHasRead());
    response.setEditable(model.getIsEditable());
    response.setReadCount(model.getReadCount());
    response.setUserCount(model.getUserCount());
    return response;
  }

  /**
   * 事务提交后执行指定动作；无活动事务时立即执行。
   * 用于把 WebSocket 广播推迟到事务提交之后，避免客户端收到事务未提交或回滚的数据
   *
   * @param action
   */
  private void runAfterCommit(Runnable action) {
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
        @Override
        public void afterCommit() {
          action.run();
        }
      });
    } else {
      action.run();
    }
  }

  /**
   * 发布群公告时：落库一条群公告消息进群消息流，并广播给所有群成员
   *
   * @param group
   * @param announcement
   */
  private void broadcastAnnouncementMessage(GroupRepositoryModel group,
      GroupAnnouncementModel announcement) {
    // 发布者
    User creator = new User()
        .setId(announcement.getCreatedUserId())
        .setUid(announcement.getCreatedUserUid())
        .setNickname(announcement.getCreatedUserNickname())
        .setAvatar(announcement.getCreatedUserAvatar())
        .setType(UserType.USER);

    // 群组
    User groupUser = User.from(group);

    // 公告内容
    AnnouncementSegment segment = new AnnouncementSegment();
    segment.setAnnouncementId(announcement.getId());
    segment.setContent(announcement.getContent());
    segment.setDeleted(0);

    // 添加公告消息
    MessageRepositoryModel messageModel = new MessageRepositoryModel()
        .setFromId(creator.getId())
        .setToId(group.getId())
        .setContent(List.of(segment))
        .setStatus(0)
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(creator.getId())
        .setUpdatedUserId(creator.getId());
    groupMessageRepository.add(messageModel);

    // 发布者的群消息已读游标推进到公告消息，避免公告计数显示为未读
    groupMessageRepository.addLastRead(group.getId(), creator.getId(), messageModel.getId());

    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(creator));
    message.setTo(MessageUserRef.of(groupUser));
    message.setContent(List.of(segment));
    message.setStatus(0);
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));

    // 推送给所有群成员
    List<GroupUserModel> users = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
    runAfterCommit(() -> {
      for (GroupUserModel user : users) {
        wsMessageSender.sendMessageEvent(user.getUid(), message);
      }
    });
  }

  /**
   * 推送公告事件给群内成员
   *
   * @param payload
   * @param groupId
   * @param excludeUid
   */
  private void broadcastAnnouncementEvent(Map<String, Object> payload, Long groupId, Long excludeUid) {
    List<GroupUserModel> users = groupUserMapper.getUsersByGroupId(groupId, SpaceContext.requireSpaceId());
    runAfterCommit(() -> {
      for (GroupUserModel user : users) {
        if (excludeUid != null && user.getId().equals(excludeUid)) {
          continue;
        }
        Map<String, Object> userPayload = new HashMap<>(payload);
          List<GroupMessageInfo> infos = groupMessageInfoMapper.getGroupMessageInfoList(user.getId(), List.of(groupId),
              user.getUid(), SpaceContext.requireSpaceId());
        GroupMessageInfo info = (infos == null || infos.isEmpty()) ? null : infos.get(0);
        userPayload.put("unread", info != null && info.getUnread() != null ? info.getUnread() : 0);
        userPayload.put("announcementUnread",
            info != null && info.getAnnouncementUnread() != null ? info.getAnnouncementUnread() : 0);
        wsMessageSender.sendUserEvent(user.getUid(), userPayload);
      }
    });
  }

  /**
   * 推送公告已读事件给公告创建者
   *
   * @param groupUid
   * @param model
   */
  private void sendAnnouncementReadEvent(String groupUid, GroupAnnouncementModel model) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.ANNOUNCEMENT_READ.name());
    payload.put("groupUid", groupUid);
    payload.put("announcementId", model.getId());
    payload.put("readCount", model.getReadCount());
    payload.put("userCount", model.getUserCount());
    wsMessageSender.sendUserEvent(model.getCreatedUserUid(), payload);
  }
}
