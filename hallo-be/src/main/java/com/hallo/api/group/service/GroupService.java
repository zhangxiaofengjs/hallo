package com.hallo.api.group.service;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.group.dto.request.CreateGroupRequest;
import com.hallo.api.group.dto.request.AddUsersToGroupRequest;
import com.hallo.api.group.dto.request.CreateGroupAnnouncementRequest;
import com.hallo.api.group.dto.request.UpdateGroupAnnouncementRequest;
import com.hallo.api.group.dto.response.GroupAnnouncementReadStatusResponse;
import com.hallo.api.group.dto.response.GroupUserResponse;
import com.hallo.api.group.dto.response.GroupAnnouncementReadUserResponse;
import com.hallo.api.group.mapper.model.GroupAnnouncementReadModel;
import com.hallo.api.group.dto.response.GroupAnnouncementResponse;
import com.hallo.api.group.mapper.GroupAnnouncementMapper;
import com.hallo.api.group.mapper.GroupUserMapper;
import com.hallo.api.group.mapper.model.GroupAnnouncementModel;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;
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

    /**
     * 根据uid查询群组及判断群组是否存在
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
        userGroupRepository.addUserToGroup(userGroup);
    }

    /**
     * 添加用户到群组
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
            userGroupRepository.addUserToGroup(userGroup);

            // 将自己创建的公告自动标记已读
            announcementMapper.addReadBatchForOwnAnnouncements(group.getId(), user.getId());
        }
    }

    /**
     * 查询群组成员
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
        userGroupRepository.removeUserFromGroup(group.getId(), user.getId());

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
     * @param groupUid
     * @return
     */
    public List<GroupAnnouncementResponse> getAnnouncements(String groupUid) {
        // 查询当前群组
        GroupRepositoryModel group = getGroup(groupUid);

        // 查询群公告
        List<GroupAnnouncementModel> models = announcementMapper.getAnnouncementsByGroupId(group.getId(), SecurityContext.getLoginUserId());
        return models.stream().map(this::toGroupAnnouncementResponse).toList();
    }

    /**
     * 查询未读群公告
     * @param groupUid
     * @return
     */
    public List<GroupAnnouncementResponse> getUnreadAnnouncements(String groupUid) {
        // 查询当前群组
        GroupRepositoryModel group = getGroup(groupUid);

        // 查询未读群公告
        List<GroupAnnouncementModel> models = announcementMapper.getUnreadAnnouncementsByGroupId(group.getId(), SecurityContext.getLoginUserId(), 3);
        return models.stream().map(this::toGroupAnnouncementResponse).toList();
    }

    /**
     * 创建群公告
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
        GroupAnnouncementModel model = announcementMapper.getAnnouncementById(announcement.getId(), SecurityContext.getLoginUserId());
        return toGroupAnnouncementResponse(model);
    }

    /**
     * 更新群公告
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
        getGroup(groupUid);

        // 查询群公告
        GroupAnnouncementModel announcementModel = announcementMapper.getAnnouncementById(announcementId, SecurityContext.getLoginUserId());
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
    }

    /**
     * 删除群公告
     * @param groupUid
     * @param announcementId
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteAnnouncement(String groupUid, Integer announcementId) {
        // 判断当前群组是否存在
        getGroup(groupUid);

        // 查询群公告
        GroupAnnouncementModel announcementModel = announcementMapper.getAnnouncementById(announcementId, SecurityContext.getLoginUserId());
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
    }

    /**
     * 标记群公告为已读
     * @param groupUid
     * @param announcementId
     */
    @Transactional(rollbackFor = Exception.class)
    public void markAsRead(String groupUid, Integer announcementId) {
        // 判断当前群组是否存在
        getGroup(groupUid);

        // 当前用户是否已读该群公告
        int count = announcementMapper.hasRead(announcementId, SecurityContext.getLoginUserId());
        if (count == 0) {
            // 当前用户已读该群公告
            announcementMapper.addRead(announcementId, SecurityContext.getLoginUserId());
        }
    }

    /**
     * 标记全部群公告为已读
     * @param groupUid
     */
    @Transactional(rollbackFor = Exception.class)
    public void markAllAsRead(String groupUid) {
        // 查询当前群组
        Integer groupId = getGroup(groupUid).getId();

        // 当前用户已读全部群公告
        announcementMapper.addReadBatch(groupId, SecurityContext.getLoginUserId());
    }

    /**
     * 切换群公告置顶状态
     * @param groupUid
     * @param announcementId
     */
    @Transactional(rollbackFor = Exception.class)
    public void togglePin(String groupUid, Integer announcementId) {
        // 判断当前群组是否存在
        getGroup(groupUid);

        // 查询群公告
        GroupAnnouncementModel announcementModel = announcementMapper.getAnnouncementById(announcementId, SecurityContext.getLoginUserId());
        if (announcementModel == null) {
            BizException.throwException("公告不存在");
        }
        if (!announcementModel.getCreatedUserId().equals(SecurityContext.getLoginUserId())) {
            BizException.throwException("只能置顶自己的公告");
        }

        // 更新群公告置顶状态
        announcementMapper.togglePin(announcementId);
    }

    /**
     * 查询群公告已读状态
     * @param groupUid
     * @param announcementId
     * @return
     */
    public GroupAnnouncementReadStatusResponse getReadStatus(String groupUid, Integer announcementId) {
        // 查询当前群组
        GroupRepositoryModel group = getGroup(groupUid);

        // 查询群公告
        GroupAnnouncementModel announcement = announcementMapper.getAnnouncementById(announcementId, SecurityContext.getLoginUserId());
        if (announcement == null) {
            BizException.throwException("公告不存在");
        }
        if (!announcement.getCreatedUserId().equals(SecurityContext.getLoginUserId())) {
            BizException.throwException("只有公告创建者可以查看已读状态");
        }

        // 查询群公告已读状态
        List<GroupAnnouncementReadModel> allUsers = announcementMapper.getReadStatusByAnnouncementId(group.getId(), announcementId);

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
        response.setEdited(model.getEdited());
        return response;
    }

    private GroupUserResponse toGroupUserResponse(UserRepositoryModel model) {
        GroupUserResponse response = new GroupUserResponse();
        response.setUid(model.getUid());
        response.setNickname(model.getNickname());
        response.setAvatar(model.getAvatar());
        response.setStatus(model.getStatus());
        response.setPersonalSignature(model.getPersonalSignature());
        response.setPersonalStatus(model.getPersonalStatus());
        return response;
    }
}
