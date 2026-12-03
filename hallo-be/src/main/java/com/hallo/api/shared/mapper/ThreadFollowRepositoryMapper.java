package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.shared.mapper.model.ThreadFollowModel;

/**
 * 消息列关注数据访问（仅聊天推送所需的最小集合）
 */
@Mapper
public interface ThreadFollowRepositoryMapper {
  /** 关注（已存在则忽略） */
  int add(ThreadFollowModel model);

  /** 删除某条消息列的全部关注 */
  int delete(@Param("chatType") UserType chatType, @Param("threadId") Long threadId);

  /** 消息列关注者 id 集合 */
  List<Long> getFollowedUserIds(@Param("chatType") UserType chatType,
      @Param("threadId") Long threadId, @Param("spaceId") Long spaceId);
}
