package com.hallo.api.group.service;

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
import com.hallo.api.group.dto.request.AddUsersToGroupRequest;
import com.hallo.api.group.mapper.GroupUserMapper;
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

    /**
     * 添加群组
     */
    @Transactional(rollbackFor = Exception.class)
    public void addGroup(String name) {
        if (name == null || name.trim().isEmpty()) {
            BizException.throwException("群组名称不能为空");
        }

        // 添加群组
        GroupRepositoryModel group = new GroupRepositoryModel();
        group.setName(name.trim());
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
     */
    @Transactional(rollbackFor = Exception.class)
    public void addUsersToGroup(AddUsersToGroupRequest request) {
        if (FWList.isEmpty(request.getUserUids())) {
            BizException.throwException("未选择联系人");
        }

        // 查询当前群组
        GroupRepositoryParam groupParam = new GroupRepositoryParam();
        groupParam.setUid(request.getGroupUid());
        List<GroupRepositoryModel> groups = groupRepository.getGroupList(groupParam);
        if (FWList.isEmpty(groups)) {
            BizException.throwException("指定群组不存在:{}", request.getGroupUid());
        }
        GroupRepositoryModel group = groups.get(0);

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
        }
    }

    /**
     * 查询群组成员
     */
    public List<UserRepositoryModel> getUsersFromGroup(String groupUid) {
        GroupRepositoryParam groupParam = new GroupRepositoryParam();
        groupParam.setUid(groupUid);
        List<GroupRepositoryModel> groups = groupRepository.getGroupList(groupParam);
        if (FWList.isEmpty(groups)) {
            BizException.throwException("指定群组不存在:{}", groupUid);
        }

        return groupUserMapper.getUsersByGroupId(groups.get(0).getId());
    }

    /**
     * 从群组移除成员
     */
    @Transactional(rollbackFor = Exception.class)
    public boolean removeUserFromGroup(String groupUid, String userUid) {
        GroupRepositoryParam groupParam = new GroupRepositoryParam();
        groupParam.setUid(groupUid);
        List<GroupRepositoryModel> groups = groupRepository.getGroupList(groupParam);
        if (FWList.isEmpty(groups)) {
            BizException.throwException("指定群组不存在:{}", groupUid);
        }

        UserRepositoryModel user = userRepository.getUserByUid(userUid);
        if (user == null) {
            BizException.throwException("指定用户不存在:{}", userUid);
        }

        userGroupRepository.removeUserFromGroup(groups.get(0).getId(), user.getId());

        // 无成员时删除群组
        List<UserRepositoryModel> users = groupUserMapper.getUsersByGroupId(groups.get(0).getId());
        if (FWList.isEmpty(users)) {
            groupRepository.deleteGroup(groups.get(0).getId());
            return true;
        }
        return false;
    }
}
