package com.hallo.api.group.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.BeanUtils;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.MessageUserRef;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.common.enums.MessageStatus;
import com.hallo.api.common.enums.UserEventType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.common.event.GroupDeletedEvent;
import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.vo.NoticeSegment;
import com.hallo.api.components.ws.WsMessageSender;
import com.hallo.api.group.dto.request.AddUsersToGroupRequest;
import com.hallo.api.group.dto.request.CreateGroupRequest;
import com.hallo.api.group.dto.request.SetGroupAdminsRequest;
import com.hallo.api.group.dto.request.TransferOwnerRequest;
import com.hallo.api.group.dto.request.UpdateGroupRequest;
import com.hallo.api.group.dto.response.GroupUserResponse;
import com.hallo.api.group.mapper.GroupUserMapper;
import com.hallo.api.group.mapper.model.GroupUserModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.user.mapper.model.GroupModel;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.UserCache;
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
  private final GroupMessageRepository groupMessageRepository;
  private final UserCache userCache;
  private final WsMessageSender wsMessageSender;
  private final ApplicationEventPublisher eventPublisher;
  private final GroupAnnouncementService announcementService;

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
    group.setCreatedUserId(SecurityContext.getUserId());
    group.setUpdatedUserId(SecurityContext.getUserId());
    groupRepository.addGroup(group);

    // 将当前用户绑定到群组
    UserGroupRepositoryModel userGroup = new UserGroupRepositoryModel();
    userGroup.setUserId(SecurityContext.getUserId());
    userGroup.setGroupId(group.getId());
    userGroup.setRole(GroupRoleType.OWNER);
    userGroup.setCreatedUserId(SecurityContext.getUserId());
    userGroup.setUpdatedUserId(SecurityContext.getUserId());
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

    GroupRoleType groupRoleType = getRole(group.getId(), SecurityContext.getUserId());
    if (groupRoleType != GroupRoleType.OWNER && groupRoleType != GroupRoleType.ADMIN) {
      BizException.throwException("无权添加群成员");
    }

    // 添加前的成员（用于通知）
    List<GroupUserModel> existingMembers = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
    List<String> addedUids = new ArrayList<>();
    List<String> addedNicknames = new ArrayList<>();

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
      userGroup.setRole(GroupRoleType.MEMBER);
      userGroup.setCreatedUserId(SecurityContext.getUserId());
      userGroup.setUpdatedUserId(SecurityContext.getUserId());
      userGroupRepository.add(userGroup);

      initNewMemberReadState(group.getId(), user.getId());

      addedUids.add(user.getUid());
      addedNicknames.add(user.getNickname());
    }

    // 通知原成员 + 新成员
    Set<String> notifyUids = new LinkedHashSet<>();
    for (GroupUserModel member : existingMembers) {
      if (member.getUid() != null) {
        notifyUids.add(member.getUid());
      }
    }
    notifyUids.addAll(addedUids);

    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.GROUP_MEMBER_ADDED.name());
    payload.put("groupUid", groupUid);
    payload.put("groupName", group.getName());
    payload.put("operatorUid", SecurityContext.getUserUid());
    payload.put("operatorNickname", SecurityContext.getUser().getNickname());
    payload.put("memberUids", addedUids);
    payload.put("memberNicknames", addedNicknames);
    sendEventToUsers(notifyUids, payload);

    // 广播群成员变更事件（刷新成员列表/角色）
    broadcastGroupUserChanged(group);

    String names = String.join("、", addedNicknames);
    String text = SecurityContext.getUser().getNickname() + " 将 " + names + " 加入了群聊";
    broadcastMemberChangeNotice(group, SecurityContext.getUser(), text);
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
    List<GroupUserModel> models = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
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

    GroupRoleType targetRole = userGroupRepository.getRole(group.getId(), user.getId());
    if (targetRole == null) {
      BizException.throwException("用户不是群成员:{}", user.getNickname());
    }

    boolean isSelf = user.getId().equals(SecurityContext.getUserId());
    if (!isSelf) {
      GroupRoleType groupRoleType = getRole(group.getId(), SecurityContext.getUserId());
      if (groupRoleType != GroupRoleType.OWNER && groupRoleType != GroupRoleType.ADMIN) {
        BizException.throwException("无权移除群成员");
      }
      if (targetRole == GroupRoleType.OWNER) {
        BizException.throwException("群主不能被移除");
      }
      if (groupRoleType == GroupRoleType.ADMIN && targetRole != GroupRoleType.MEMBER) {
        BizException.throwException("管理员只能移除普通成员");
      }
    }

    // 移除前的成员（含被移除者，用于通知）
    List<GroupUserModel> membersBefore = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());

    // 删除该用户在群内所有公告的已读记录
    announcementService.deleteReadsByUserInGroup(group.getId(), user.getId());

    // 从群组移除成员
    userGroupRepository.delete(group.getId(), user.getId());

    // 被移除者为群主（仅自己退群场景）时触发自动转让
    Long newOwnerUserId = null;
    if (targetRole == GroupRoleType.OWNER) {
      // 查询群内最早加入的管理员
      newOwnerUserId = userGroupRepository.getEarliestAdminUserId(group.getId());
      if (newOwnerUserId == null) {
        newOwnerUserId = userGroupRepository.getEarliestMemberUserId(group.getId());
      }
      if (newOwnerUserId != null) {
        // 更新群主
        UserGroupRepositoryModel update = new UserGroupRepositoryModel();
        update.setGroupId(group.getId());
        update.setUserId(newOwnerUserId);
        update.setRole(GroupRoleType.OWNER);
        update.setUpdatedUserId(SecurityContext.getUserId());
        userGroupRepository.update(update);
      }
    }

    // 无成员时删除群组
    List<GroupUserModel> remaining = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
    boolean groupDeleted = false;
    if (FWList.isEmpty(remaining)) {
      groupRepository.deleteGroup(group.getId());
      groupDeleted = true;
      // 群没了：让其它业务层清掉指向该群的数据（如发到群里的计划任务）
      eventPublisher.publishEvent(new GroupDeletedEvent(group.getId()));
    }

    Set<String> notifyUids = new LinkedHashSet<>();
    for (GroupUserModel member : membersBefore) {
      if (member.getUid() != null) {
        notifyUids.add(member.getUid());
      }
    }

    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.GROUP_MEMBER_REMOVED.name());
    payload.put("groupUid", groupUid);
    payload.put("groupName", group.getName());
    payload.put("operatorUid", SecurityContext.getUserUid());
    payload.put("operatorNickname", SecurityContext.getUser().getNickname());
    payload.put("memberUid", user.getUid());
    payload.put("memberNickname", user.getNickname());
    payload.put("groupDeleted", groupDeleted);
    sendEventToUsers(notifyUids, payload);

    if (!groupDeleted) {
      broadcastGroupUserChanged(group);
      if (newOwnerUserId != null) {
        broadcastGroupRoleChanged(group);
      }

      User actor = SecurityContext.getUser();
      String text = actor.getUid().equals(user.getUid())
          ? user.getNickname() + " 离开了群聊"
          : actor.getNickname() + " 将 " + user.getNickname() + " 移出了群聊";
      broadcastMemberChangeNotice(group, actor, text);
    }

    return groupDeleted;
  }

  /**
   * 向指定用户推送 WebSocket 事件
   */
  private void sendEventToUsers(Set<String> userUids, Map<String, Object> payload) {
    runAfterCommit(() -> {
      for (String uid : userUids) {
        wsMessageSender.sendUserEvent(uid, payload);
      }
    });
  }

  /**
   * 新成员入群：历史主会话消息与群公告视为已读；入群后的普通消息正常计未读，系统 notice 不计未读。
   */
  private void initNewMemberReadState(Long groupId, Long userId) {
    announcementService.markAllReadsForUser(groupId, userId);
    Long maxMessageId = groupMessageRepository.getMaxMessageId(groupId);
    if (maxMessageId != null && maxMessageId > 0) {
      groupMessageRepository.addLastRead(groupId, userId, maxMessageId);
    }
  }

  /**
   * 群成员变动：落库一条 notice 消息进群消息流并广播给所有群成员
   */
  private void broadcastMemberChangeNotice(GroupRepositoryModel group, User fromUser, String text) {
    GroupModel groupModel = new GroupModel();
    BeanUtils.copyProperties(group, groupModel);
    User groupUser = User.from(groupModel);

    List<MessageSegment> content = List.of(new NoticeSegment(text));

    MessageRepositoryModel messageModel = new MessageRepositoryModel()
        .setFromId(fromUser.getId())
        .setToId(group.getId())
        .setContent(content)
        .setStatus(MessageStatus.NORMAL.getValue())
        .setRead(0)
        .setTimestamp(LocalDateTime.now())
        .setCreatedUserId(fromUser.getId())
        .setUpdatedUserId(fromUser.getId());
    groupMessageRepository.add(messageModel);

    // 操作者触发的系统 notice 视为已读，避免邀请/移出后自己侧栏多出未读
    groupMessageRepository.addLastRead(group.getId(), fromUser.getId(), messageModel.getId());

    Message message = new Message();
    message.setId(messageModel.getId());
    message.setFrom(MessageUserRef.of(fromUser));
    message.setTo(MessageUserRef.of(groupUser));
    message.setContent(content);
    message.setStatus(MessageStatus.NORMAL.getValue());
    message.setTimestamp(FWDate.toEpochMs(messageModel.getTimestamp()));

    List<GroupUserModel> users = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
    List<String> uids = users.stream().map(GroupUserModel::getUid).toList();
    runAfterCommit(() -> wsMessageSender.sendMessageEvent(uids, message));
  }

  /**
   * 更新群组信息
   *
   * @param groupUid
   * @param request
   */
  @Transactional(rollbackFor = Exception.class)
  public void updateGroup(String groupUid, UpdateGroupRequest request) {
    String name = null;
    if (request.getName() != null) {
      name = request.getName().trim();
      if (name.isEmpty()) {
        BizException.throwException("群组名称不能为空");
      }
    }

    GroupRepositoryModel group = getGroup(groupUid);
    GroupRoleType groupRoleType = getRole(group.getId(), SecurityContext.getUserId());
    if (groupRoleType != GroupRoleType.OWNER && groupRoleType != GroupRoleType.ADMIN) {
      BizException.throwException("无权修改群组信息");
    }

    // 更新群组
    GroupRepositoryModel update = new GroupRepositoryModel();
    update.setId(group.getId());
    update.setName(name);
    update.setAvatar(request.getAvatar());
    update.setUpdatedUserId(SecurityContext.getUserId());
    groupRepository.updateGroup(update);

    // 广播群组更新事件
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.GROUP_UPDATED.name());
    payload.put("groupUid", groupUid);
    payload.put("name", name != null ? name : group.getName());
    payload.put("avatar", request.getAvatar() != null ? request.getAvatar() : group.getAvatar());
    broadcastGroupEvent(payload, group.getId());
  }

  /**
   * 设置群管理员
   *
   * @param groupUid
   * @param request
   */
  @Transactional(rollbackFor = Exception.class)
  public void setGroupAdmins(String groupUid, SetGroupAdminsRequest request) {
    GroupRepositoryModel group = getGroup(groupUid);
    GroupRoleType groupRoleType = getRole(group.getId(), SecurityContext.getUserId());
    if (groupRoleType != GroupRoleType.OWNER) {
      BizException.throwException("只有群主可以设置管理员");
    }

    // 名单可为空（表示清空全部管理员，群主不受影响）
    List<String> userUids = request.getUserUids() == null ? List.of() : request.getUserUids();

    // 名单内的设为管理员，不在名单内的管理员降为成员
    List<GroupUserModel> groupUsers = groupUserMapper.getUsersByGroupId(group.getId(), SpaceContext.requireSpaceId());
    for (GroupUserModel groupUser : groupUsers) {
      if (groupUser.getGroupRole() == GroupRoleType.OWNER) {
        continue;
      }
      GroupRoleType roleType = userUids.contains(groupUser.getUid()) ? GroupRoleType.ADMIN
          : GroupRoleType.MEMBER;
      if (groupUser.getGroupRole() != roleType) {
        UserGroupRepositoryModel update = new UserGroupRepositoryModel();
        update.setGroupId(group.getId());
        update.setUserId(groupUser.getId());
        update.setRole(roleType);
        update.setUpdatedUserId(SecurityContext.getUserId());
        userGroupRepository.update(update);
      }
    }

    // 广播群成员角色变更事件
    broadcastGroupRoleChanged(group);
  }

  /**
   * 转让群主
   *
   * @param groupUid
   * @param request
   */
  @Transactional(rollbackFor = Exception.class)
  public void transferOwner(String groupUid, TransferOwnerRequest request) {
    GroupRepositoryModel group = getGroup(groupUid);
    GroupRoleType groupRoleType = getRole(group.getId(), SecurityContext.getUserId());
    if (groupRoleType != GroupRoleType.OWNER) {
      BizException.throwException("只有群主可以转让群主");
    }

    UserRepositoryModel user = userRepository.getUserByUid(request.getUserUid());
    if (user == null) {
      BizException.throwException("指定用户不存在:{}", request.getUserUid());
    }

    GroupRoleType targetGroupRoleType = getRole(group.getId(), user.getId());
    if (targetGroupRoleType == null) {
      BizException.throwException("用户不是群成员:{}", user.getNickname());
    }

    if (targetGroupRoleType == GroupRoleType.OWNER) {
      BizException.throwException("目标用户已是群主:{}", user.getNickname());
    }

    // 原群主降为普通成员
    UserGroupRepositoryModel oldOwnerUpdate = new UserGroupRepositoryModel();
    oldOwnerUpdate.setGroupId(group.getId());
    oldOwnerUpdate.setUserId(SecurityContext.getUserId());
    oldOwnerUpdate.setRole(GroupRoleType.MEMBER);
    oldOwnerUpdate.setUpdatedUserId(SecurityContext.getUserId());
    userGroupRepository.update(oldOwnerUpdate);

    // 目标升为群主
    UserGroupRepositoryModel newOwnerUpdate = new UserGroupRepositoryModel();
    newOwnerUpdate.setGroupId(group.getId());
    newOwnerUpdate.setUserId(user.getId());
    newOwnerUpdate.setRole(GroupRoleType.OWNER);
    newOwnerUpdate.setUpdatedUserId(SecurityContext.getUserId());
    userGroupRepository.update(newOwnerUpdate);

    // 广播群成员角色变更事件
    broadcastGroupRoleChanged(group);
  }

  /**
   * 查询当前登录用户在群内的角色
   *
   * @param groupId
   * @return
   */
  private GroupRoleType getRole(Long groupId, Long userId) {
    GroupRoleType role = userGroupRepository.getRole(groupId, userId);
    if (role == null) {
      BizException.throwException("您不是该群成员");
    }
    return role;
  }

  /**
   * 广播群成员变更事件
   *
   * @param group
   */
  private void broadcastGroupUserChanged(GroupRepositoryModel group) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.GROUP_USER_CHANGED.name());
    payload.put("groupUid", group.getUid());
    broadcastGroupEvent(payload, group.getId());
  }

  /**
   * 广播群成员角色变更事件
   *
   * @param group
   */
  private void broadcastGroupRoleChanged(GroupRepositoryModel group) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("eventType", UserEventType.GROUP_ROLE_CHANGED.name());
    payload.put("groupUid", group.getUid());
    broadcastGroupEvent(payload, group.getId());
  }

  /**
   * 推送群事件给所有群成员
   *
   * @param payload
   * @param groupId
   */
  private void broadcastGroupEvent(Map<String, Object> payload, Long groupId) {
    List<GroupUserModel> users = groupUserMapper.getUsersByGroupId(groupId, SpaceContext.requireSpaceId());
    runAfterCommit(() -> {
      for (GroupUserModel user : users) {
        wsMessageSender.sendUserEvent(user.getUid(), payload);
      }
    });
  }

  private GroupUserResponse toGroupUserResponse(GroupUserModel user) {
    GroupUserResponse response = new GroupUserResponse();
    response.setUid(user.getUid());
    response.setNickname(user.getNickname());
    response.setAccount(user.getAccount());
    response.setMail(user.getMail());
    response.setAvatar(user.getAvatar());
    response.setStatus(userCache.getStatus(user.getUid()));
    response.setPersonalSignature(user.getPersonalSignature());
    response.setPersonalStatus(user.getPersonalStatus());
    response.setGroupRole(user.getGroupRole());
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

}
