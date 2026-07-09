package com.hallo.api.group.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.shared.mapper.model.UserRepositoryModel;

@Mapper
public interface GroupUserMapper {
    List<UserRepositoryModel> getUsersByGroupId(Integer groupId);
}
