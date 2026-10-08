package com.hallo.api.group.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.group.mapper.model.GroupUserModel;

@Mapper
public interface GroupUserMapper {
  List<GroupUserModel> getUsersByGroupId(@Param("groupId") Long groupId, @Param("spaceId") Long spaceId);
}
