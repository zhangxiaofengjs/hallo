package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;

@Mapper
public interface UserGroupRepositoryMapper {
    List<UserGroupRepositoryModel> getByGroupId(@Param("groupId") Integer groupId);

    int addUserToGroup(UserGroupRepositoryModel userGroup);

    int removeUserFromGroup(@Param("groupId") Integer groupId, @Param("userId") Integer userId);

    int removeUserFromAllGroups(Integer userId);
}