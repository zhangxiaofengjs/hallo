package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;

@Mapper
public interface GroupRepositoryMapper {
  List<GroupRepositoryModel> getGroupList(GroupRepositoryParam parameter);

  int add(GroupRepositoryModel group);

  int update(GroupRepositoryModel group);

  int delete(@Param("groupId") Long groupId, @Param("spaceId") Long spaceId);
}
