package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.UserGroupRepositoryMapper;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserGroupRepository {
    private final UserGroupRepositoryMapper userGroupRepositoryMapper;

    /**
     * 根据群组ID获取群成员关系列表
     *
     * @param groupId
     * @return
     */
    public List<UserGroupRepositoryModel> getByGroupId(Integer groupId) {
        return userGroupRepositoryMapper.getByGroupId(groupId);
    }

    /**
     * 将用户绑定到群组
     *
     * @param userGroup
     * @return
     */
    public void addUserToGroup(UserGroupRepositoryModel userGroup) {
        userGroupRepositoryMapper.addUserToGroup(userGroup);
    }

    /**
     * 从群组中移除用户
     * @param groupId
     * @param userId
     */
    public void removeUserFromGroup(Integer groupId, Integer userId) {
        userGroupRepositoryMapper.removeUserFromGroup(groupId, userId);
    }

    /**
     * 根据用户ID解绑群组
     *
     * @param uid
     * @return
     */
    public void removeUserFromAllGroups(Integer userId) {
        userGroupRepositoryMapper.removeUserFromAllGroups(userId);
    }

}
