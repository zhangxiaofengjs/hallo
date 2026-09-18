package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 用户-好友关系表
 */
@Mapper
public interface UserFriendRepositoryMapper {
  int add(@Param("userId") Long userId, @Param("friendId") Long friendId);

  int delete(@Param("userId") Long userId, @Param("friendId") Long friendId);

  int deleteAllByUser(@Param("userId") Long userId);

  List<String> getFriendUids(@Param("userId") Long userId);
}
