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
     * 获取群成员关系列表
     *
     * @param groupId
     * @return
     */
    public List<UserGroupRepositoryModel> getUserGroupList(Integer groupId) {
        return userGroupRepositoryMapper.getUserGroupList(groupId);
    }

    /**
     * 将用户绑定到群组
     *
     * @param userGroup
     * @return
     */
    public void add(UserGroupRepositoryModel userGroup) {
        userGroupRepositoryMapper.add(userGroup);
    }

    /**
     * 删除用户群组关系
     *
     * @param groupId
     * @param userId
     */
    public void delete(Integer groupId, Integer userId) {
        userGroupRepositoryMapper.delete(groupId, userId);
    }

    /**
     * 查询与指定用户同群的所有其他成员的 UID（去重，排除自己）
     */
    public List<String> getGroupMemberUids(Integer userId) {
        return userGroupRepositoryMapper.getGroupMemberUids(userId);
    }

}
