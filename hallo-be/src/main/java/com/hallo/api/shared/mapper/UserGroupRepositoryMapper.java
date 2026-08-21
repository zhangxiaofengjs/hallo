package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;

@Mapper
public interface UserGroupRepositoryMapper {
  List<UserGroupRepositoryModel> getUserGroupList(@Param("groupId") Long groupId);

  int add(UserGroupRepositoryModel userGroup);

  int delete(@Param("groupId") Long groupId, @Param("userId") Long userId);

  /**
   * 查询与指定用户同群的所有其他成员的 UID（去重，排除自己）
   */
  List<String> getGroupMemberUids(@Param("userId") Long userId);
}