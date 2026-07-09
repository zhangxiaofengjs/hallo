package com.hallo.api.shared.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;

@Mapper
public interface UserGroupRepositoryMapper {
    int addUserToGroup(UserGroupRepositoryModel userGroup);

    int removeUserFromGroup(@Param("groupId") Integer groupId, @Param("userId") Integer userId);

    int removeUserFromAllGroups(Integer userId);
}