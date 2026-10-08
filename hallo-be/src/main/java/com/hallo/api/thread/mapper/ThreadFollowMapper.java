package com.hallo.api.thread.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.thread.mapper.model.FollowUnreadModel;
import com.hallo.api.thread.mapper.model.ThreadFollowModel;

@Mapper
public interface ThreadFollowMapper {

  /** add：冲突（已关注）时仅刷新更新人/时间，不动已读游标 */
  int add(ThreadFollowModel model);

  /** 取关：删行（连同游标） */
  int deleteByUserAndThread(@Param("userId") Long userId,
      @Param("chatType") String chatType, @Param("threadId") Long threadId,
      @Param("spaceId") Long spaceId);

  int deleteByThread(@Param("chatType") String chatType, @Param("threadId") Long threadId);

  /** 消息列关注者集合（回复推送受众） */
  List<Long> getFollowedUserIds(@Param("chatType") String chatType,
      @Param("threadId") Long threadId, @Param("spaceId") Long spaceId);

  /** 关注且有未读的消息列（回复 id > 已读游标且排除本人发送；含会话名标题） */
  List<FollowUnreadModel> getUnreadFollowedThreads(@Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  ThreadFollowModel getByUserAndThread(@Param("userId") Long userId,
      @Param("chatType") String chatType, @Param("threadId") Long threadId,
      @Param("spaceId") Long spaceId);

  /** 推进已读游标（GREATEST 单调递增；无行时影响 0 行） */
  int advanceReadCursor(@Param("userId") Long userId,
      @Param("chatType") String chatType, @Param("threadId") Long threadId,
      @Param("lastReadReplyId") Long lastReadReplyId, @Param("spaceId") Long spaceId);
}
