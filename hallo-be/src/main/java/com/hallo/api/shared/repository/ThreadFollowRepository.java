package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.shared.mapper.ThreadFollowRepositoryMapper;
import com.hallo.api.shared.mapper.model.ThreadFollowModel;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

/**
 * 消息列关注关系（t_thread_follow）的共享数据访问。
 *
 * <p>仅暴露聊天推送所需的最小集合；关注状态、已读游标、未读列表等仍在 thread 业务层。
 */
@Repository
@RequiredArgsConstructor
public class ThreadFollowRepository {
  private final ThreadFollowRepositoryMapper threadFollowRepositoryMapper;

  /** 发送回复时自动关注（幂等，已存在不更新） */
  public void add(Long userId, UserType chatType, Long threadId) {
    threadFollowRepositoryMapper.add(new ThreadFollowModel()
        .setUserId(userId)
        .setChatType(chatType)
        .setThreadId(threadId)
        .setCreatedUserId(userId)
        .setUpdatedUserId(userId)
        .setSpaceId(SpaceContext.requireSpaceId()));
  }

  /** 删除某条消息列的全部关注 */
  public void delete(UserType chatType, Long threadId) {
    threadFollowRepositoryMapper.delete(chatType, threadId);
  }

  /** 消息列关注者 id 集合 */
  public List<Long> getFollowedUserIds(UserType chatType, Long threadId) {
    return threadFollowRepositoryMapper.getFollowedUserIds(chatType, threadId,
        SpaceContext.requireSpaceId());
  }
}
