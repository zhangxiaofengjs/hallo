package com.hallo.api.thread.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.thread.mapper.model.UserOpeningThreadModel;

@Mapper
public interface UserOpeningThreadMapper {

  /** 我的消息列 Tab 列表（按 c_id 升序） */
  List<UserOpeningThreadModel> getListByUser(@Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  /** add：INSERT ON CONFLICT DO NOTHING（天然去重），随后由 service 查回 */
  int add(UserOpeningThreadModel model);

  UserOpeningThreadModel getByUserAndThread(@Param("userId") Long userId,
      @Param("chatType") String chatType, @Param("threadId") Long threadId,
      @Param("spaceId") Long spaceId);

  /** 关闭单个 Tab（删行） */
  int deleteByUserAndThread(@Param("userId") Long userId,
      @Param("chatType") String chatType, @Param("threadId") Long threadId,
      @Param("spaceId") Long spaceId);

  /** 关闭全部 Tab */
  int deleteAllByUser(@Param("userId") Long userId, @Param("spaceId") Long spaceId);
}
