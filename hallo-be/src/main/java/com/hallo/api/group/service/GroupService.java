package com.hallo.api.group.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.BeanUtils;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.EventType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.AnnouncementSegment;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.components.cache.OnlineStatusCache;
import com.hallo.api.group.dto.request.AddUsersToGroupRequest;
import com.hallo.api.group.dto.request.CreateGroupAnnouncementRequest;
import com.hallo.api.group.dto.request.CreateGroupRequest;
import com.hallo.api.group.dto.request.UpdateGroupAnnouncementRequest;
import com.hallo.api.group.dto.response.GroupAnnouncementReadStatusResponse;
import com.hallo.api.group.dto.response.GroupAnnouncementReadUserResponse;
import com.hallo.api.group.dto.response.GroupAnnouncementResponse;
import com.hallo.api.group.dto.response.GroupUserResponse;
import com.hallo.api.group.mapper.GroupAnnouncementMapper;
import com.hallo.api.group.mapper.GroupUserMapper;
import com.hallo.api.group.mapper.model.GroupAnnouncementModel;
import com.hallo.api.group.mapper.model.GroupAnnouncementReadModel;
import com.hallo.api.message.mapper.GroupMessageMapper;
import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.user.dto.GroupMessageInfo;
import com.hallo.api.user.mapper.GroupMessageInfoMapper;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWDate;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class GroupService {
  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserRepository userRepository;
  private final GroupUserMapper groupUserMapper;
  private final GroupAnnouncementMapper announcementMapper;
  private final GroupMessageMapper groupMessageMapper;
  private final OnlineStatusCache onlineStatusCache;
  private final SimpMessagingTemplate messagingTemplate;
  private final GroupMessageInfoMapper groupMessageInfoMapper;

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
   * 添加群组
   *
   * @param name
   */
  @Transactional(rollbackFor = Exception.class)
  public void addGroup(CreateGroupRequest request) {
    if (request.getName() == null || request.getName().trim().isEmpty()) {
      BizException.throwException("群组名称不能为空");
    }

    // 添加群组
    GroupRepositoryModel group = new GroupRepositoryModel();
    group.setName(request.getName().trim());
    group.setCreatedUserId(SecurityContext.getLoginUserId());
    group.setUpdatedUserId(SecurityContext.getLoginUserId());
    groupRepository.addGroup(group);

    // 将当前用户绑定到群组
    UserGroupRepositoryModel userGroup = new UserGroupRepositoryModel();
    userGroup.setUserId(SecurityContext.getLoginUserId());
    userGroup.setGroupId(group.getId());
    userGroup.setCreatedUserId(SecurityContext.getLoginUserId());
    userGroup.setUpdatedUserId(SecurityContext.getLoginUserId());
    userGroupRepository.add(userGroup);
  }

  /**
   * 添加用户到群组
   *
   * @param request
   */
  @Transactional(rollbackFor = Exception.class)
  public void addUsersToGroup(String groupUid, AddUsersToGroupRequest request) {
    if (FWList.isEmpty(request.getUserUids())) {
      BizException.throwException("未选择联系人");
    }

    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 逐个添加用户
    for (String userUid : request.getUserUids()) {
      UserRepositoryModel user = userRepository.getUserByUid(userUid);
      if (user == null) {
        BizException.throwException("指定用户不存在:{}", userUid);
      }
      if (user.getStatus() == UserStatus.CANCELED) {
        BizException.throwException("用户已注销:{}", user.getNickname());
      }

      UserGroupRepositoryModel userGroup = new UserGroupRepositoryModel();
      userGroup.setUserId(user.getId());
      userGroup.setGroupId(group.getId());
      userGroup.setCreatedUserId(SecurityContext.getLoginUserId());
      userGroup.setUpdatedUserId(SecurityContext.getLoginUserId());
      userGroupRepository.add(userGroup);

      // 将自己创建的公告自动标记已读
      announcementMapper.addReadBatchForOwnAnnouncements(group.getId(), user.getId());
    }
  }

  /**
   * 查询群组成员
   *
   * @param groupUid
   * @return
   */
  public List<GroupUserResponse> getUsersFromGroup(String groupUid) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群组成员
    List<UserRepositoryModel> models = groupUserMapper.getUsersByGroupId(group.getId());
    return models.stream().map(this::toGroupUserResponse).toList();
  }

  /**
   * 从群组移除成员
   *
   * @param groupUid
   * @param userUid
   * @return
   */
  @Transactional(rollbackFor = Exception.class)
  public boolean removeUserFromGroup(String groupUid, String userUid) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询用户
    UserRepositoryModel user = userRepository.getUserByUid(userUid);
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", userUid);
    }

    // 删除该用户在群内所有公告的已读记录
    announcementMapper.deleteReadByUserInGroup(group.getId(), user.getId());

    // 从群组移除成员
    userGroupRepository.delete(group.getId(), user.getId());

    // 无成员时删除群组
    List<UserRepositoryModel> users = groupUserMapper.getUsersByGroupId(group.getId());
    if (FWList.isEmpty(users)) {
      groupRepository.deleteGroup(group.getId());
      return true;
    }
    return false;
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
    List<GroupAnnouncementModel> models = announcementMapper.getAnnouncementsByGroupId(group.getId(),
        SecurityContext.getLoginUserId());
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
    List<GroupAnnouncementModel> models = announcementMapper.getUnreadAnnouncementsByGroupId(group.getId(),
        SecurityContext.getLoginUserId());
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
    announcement.setCreatedUserId(SecurityContext.getLoginUserId());
    announcement.setUpdatedUserId(SecurityContext.getLoginUserId());
    announcementMapper.add(announcement);

    // 创建者自动已读
    announcementMapper.addRead(announcement.getId(), SecurityContext.getLoginUserId());

    // 查询刚创建的群公告
    GroupAnnouncementModel model = announcementMapper.getAnnouncementById(announcement.getId(),
        SecurityContext.getLoginUserId());

    // 落库一条群公告消息进群消息流，并广播给所有群成员
    broadcastAnnouncementMessage(group, model);

    // 推送群公告创建事件给群内其他成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", EventType.ANNOUNCEMENT_CREATED.name());
    payload.put("groupUid", group.getUid());
    payload.put("announcementId", model.getId());
    broadcastAnnouncementEvent(payload, group.getId(), SecurityContext.getLoginUserId());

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
  public void updateAnnouncement(String groupUid, Integer announcementId, UpdateGroupAnnouncementRequest request) {
    if (request.getContent() == null || request.getContent().trim().isEmpty()) {
      BizException.throwException("公告内容不能为空");
    }

    // 判断当前群组是否存在
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcementModel = announcementMapper.getAnnouncementById(announcementId,
        SecurityContext.getLoginUserId());
    if (announcementModel == null) {
      BizException.throwException("公告不存在");
    }
    if (!announcementModel.getCreatedUserId().equals(SecurityContext.getLoginUserId())) {
      BizException.throwException("只能编辑自己的公告");
    }

    // 更新群公告
    announcementMapper.updateContent(announcementId, request.getContent().trim(), SecurityContext.getLoginUserId());

    // 删除已读记录
    announcementMapper.deleteReadByAnnouncementId(announcementId);

    // 创建者自动已读
    announcementMapper.addRead(announcementId, SecurityContext.getLoginUserId());

    // 同步内容为更新后的值，避免推送事件携带修改前的旧内容
    announcementModel.setContent(request.getContent().trim());

    // 旧公告消息标记为已删除（卡片置灰显示「公告已删除」）
    Long oldMessageId = markAnnouncementMessageDeleted(group.getId(), announcementId);

    // 以最新内容新发一条公告消息进群消息流，并广播给所有群成员
    broadcastAnnouncementMessage(group, announcementModel);

    // 推送群公告更新事件给所有群成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", EventType.ANNOUNCEMENT_UPDATED.name());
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
  public void deleteAnnouncement(String groupUid, Integer announcementId) {
    // 判断当前群组是否存在
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcementModel = announcementMapper.getAnnouncementById(announcementId,
        SecurityContext.getLoginUserId());
    if (announcementModel == null) {
      BizException.throwException("公告不存在");
    }
    if (!announcementModel.getCreatedUserId().equals(SecurityContext.getLoginUserId())) {
      BizException.throwException("只能删除自己的公告");
    }

    // 删除已读记录
    announcementMapper.deleteReadByAnnouncementId(announcementId);

    // 删除群公告
    announcementMapper.delete(announcementId);

    // 群公告消息标记为已删除（卡片置灰显示「公告已删除」）
    markAnnouncementMessageDeleted(group.getId(), announcementId);

    // 推送群公告删除事件给所有群成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", EventType.ANNOUNCEMENT_DELETED.name());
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
  private Long markAnnouncementMessageDeleted(Integer groupId, Integer announcementId) {
    // 查群消息表中该公告对应的最新消息ID
    Long messageId = groupMessageMapper.getAnnouncementMessageId(groupId, announcementId);
    if (messageId == null) {
      return null;
    }

    // 查消息完整内容
    MessageModel messageModel = groupMessageMapper.getMessageById(messageId);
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
      groupMessageMapper.updateContent(messageId, messageModel.getContent(),
          SecurityContext.getLoginUserId());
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
  public void markAsRead(String groupUid, Integer announcementId) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);
    Integer loginUserId = SecurityContext.getLoginUserId();

    // 当前用户是否已读该群公告
    int count = announcementMapper.hasRead(announcementId, loginUserId);
    if (count == 0) {
      // 当前用户已读该群公告
      announcementMapper.addRead(announcementId, loginUserId);

      // 推送公告已读事件给公告创建者
      GroupAnnouncementModel model = announcementMapper.getAnnouncementById(announcementId, loginUserId);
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
    Integer loginUserId = SecurityContext.getLoginUserId();

    // 查询该用户在本群的未读公告 ID
    List<Integer> unreadIds = announcementMapper.getUnreadAnnouncementsByGroupId(group.getId(), loginUserId).stream()
        .map(GroupAnnouncementModel::getId).toList();

    // 当前用户已读全部群公告
    announcementMapper.addReadBatch(group.getId(), loginUserId);

    // 推送公告已读事件给公告创建者
    if (!unreadIds.isEmpty()) {
      Set<Integer> changedIds = new HashSet<>(unreadIds);
      List<GroupAnnouncementModel> models = announcementMapper.getAnnouncementsByGroupId(group.getId(), loginUserId);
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
  public void togglePin(String groupUid, Integer announcementId) {
    // 判断当前群组是否存在
    getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcementModel = announcementMapper.getAnnouncementById(announcementId,
        SecurityContext.getLoginUserId());
    if (announcementModel == null) {
      BizException.throwException("公告不存在");
    }
    if (!announcementModel.getCreatedUserId().equals(SecurityContext.getLoginUserId())) {
      BizException.throwException("只能置顶自己的公告");
    }

    // 更新群公告置顶状态
    announcementMapper.togglePin(announcementId);

    // 重新查询，获取置顶后的新状态
    announcementModel = announcementMapper.getAnnouncementById(announcementId, SecurityContext.getLoginUserId());

    // 推送群公告置顶事件给群内其他成员
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", EventType.ANNOUNCEMENT_PINNED.name());
    payload.put("groupUid", groupUid);
    payload.put("announcementId", announcementModel.getId());
    payload.put("pinned", announcementModel.getPinned());
    broadcastAnnouncementEvent(payload, announcementModel.getGroupId(), SecurityContext.getLoginUserId());
  }

  /**
   * 查询群公告已读状态
   *
   * @param groupUid
   * @param announcementId
   * @return
   */
  public GroupAnnouncementReadStatusResponse getReadStatus(String groupUid, Integer announcementId) {
    // 查询当前群组
    GroupRepositoryModel group = getGroup(groupUid);

    // 查询群公告
    GroupAnnouncementModel announcement = announcementMapper.getAnnouncementById(announcementId,
        SecurityContext.getLoginUserId());
    if (announcement == null) {
      BizException.throwException("公告不存在");
    }
    if (!announcement.getCreatedUserId().equals(SecurityContext.getLoginUserId())) {
      BizException.throwException("只有公告创建者可以查看已读状态");
    }

    // 查询群公告已读状态
    List<GroupAnnouncementReadModel> allUsers = announcementMapper.getReadStatusByAnnouncementId(group.getId(),
        announcementId);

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

  private GroupUserResponse toGroupUserResponse(UserRepositoryModel model) {
    GroupUserResponse response = new GroupUserResponse();
    response.setUid(model.getUid());
    response.setNickname(model.getNickname());
    response.setAccount(model.getAccount());
    response.setMail(model.getMail());
    response.setAvatar(model.getAvatar());
    response.setStatus(onlineStatusCache.getStatus(model.getUid()));
    response.setPersonalSignature(model.getPersonalSignature());
    response.setPersonalStatus(model.getPersonalStatus());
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
    GroupModel groupModel = new GroupModel();
    BeanUtils.copyProperties(group, groupModel);
    User groupUser = User.from(groupModel);

    // 公告内容
    AnnouncementSegment segment = new AnnouncementSegment();
    segment.setAnnouncementId(announcement.getId());
    segment.setContent(announcement.getContent());
    segment.setDeleted(0);

    // 添加公告消息
    MessageModel messageModel = new MessageModel()
        .setFromId(creator.getId())
        .setToId(group.getId())
        .setContent(List.of(segment))
        .setStatus(0)
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(creator.getId())
        .setUpdatedUserId(creator.getId());
    groupMessageMapper.add(messageModel);

    // 发布者的群消息已读游标推进到公告消息，避免公告计数显示为未读
    groupMessageMapper.addLastRead(group.getId(), creator.getId(), messageModel.getId());

    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(creator));
    message.setTo(MessageUserRef.of(groupUser));
    message.setContent(List.of(segment));
    message.setStatus(0);
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));

    // 推送给所有群成员
    List<UserRepositoryModel> users = groupUserMapper.getUsersByGroupId(group.getId());
    runAfterCommit(() -> {
      for (UserRepositoryModel user : users) {
        messagingTemplate.convertAndSendToUser(user.getUid(), "/message", message);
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
  private void broadcastAnnouncementEvent(Map<String, Object> payload, Integer groupId, Integer excludeUid) {
    List<UserRepositoryModel> users = groupUserMapper.getUsersByGroupId(groupId);
    runAfterCommit(() -> {
      for (UserRepositoryModel user : users) {
        if (excludeUid != null && user.getId().equals(excludeUid)) {
          continue;
        }
        Map<String, Object> userPayload = new HashMap<>(payload);
        List<GroupMessageInfo> infos = groupMessageInfoMapper.getGroupMessageInfoList(user.getId(), List.of(groupId),
            user.getUid());
        GroupMessageInfo info = (infos == null || infos.isEmpty()) ? null : infos.get(0);
        userPayload.put("unread", info != null && info.getUnread() != null ? info.getUnread() : 0);
        userPayload.put("announcementUnread",
            info != null && info.getAnnouncementUnread() != null ? info.getAnnouncementUnread() : 0);
        messagingTemplate.convertAndSendToUser(user.getUid(), "/events", userPayload);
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
    payload.put("eventType", EventType.ANNOUNCEMENT_READ.name());
    payload.put("groupUid", groupUid);
    payload.put("announcementId", model.getId());
    payload.put("readCount", model.getReadCount());
    payload.put("userCount", model.getUserCount());
    messagingTemplate.convertAndSendToUser(model.getCreatedUserUid(), "/events", payload);
  }
}
