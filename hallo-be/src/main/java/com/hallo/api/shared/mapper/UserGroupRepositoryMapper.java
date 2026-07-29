package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;

@Mapper
public interface UserGroupRepositoryMapper {
    List<UserGroupRepositoryModel> getUserGroupList(@Param("groupId") Integer groupId);

    int add(UserGroupRepositoryModel userGroup);

    int delete(@Param("groupId") Integer groupId, @Param("userId") Integer userId);
}