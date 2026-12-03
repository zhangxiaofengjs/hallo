package com.hallo.api.thread.service;

import java.util.Collections;
import java.util.List;

import org.springframework.stereotype.Service;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.shared.repository.ThreadFollowRepository;
import com.hallo.api.thread.mapper.ThreadFollowMapper;
import com.hallo.api.thread.mapper.model.FollowUnreadModel;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

/**
 * 消息列关注服务（t_thread_follow：关注关系 + 已读游标）
 */
@Service
@RequiredArgsConstructor
public class ThreadFollowService {

  private final ThreadFollowMapper threadFollowMapper;
  private final ThreadFollowRepository threadFollowRepository;

  /** 发送回复时自动关注所属消息列（回复者/被回复者/被@的人/@所有人全员都会写入，幂等：已存在则不动，不更新已读游标） */
  public void autoFollowOnSend(Long userId, String chatType, Long threadId) {
    threadFollowRepository.add(userId, UserType.valueOf(chatType), threadId);
  }

  /** 主动关注 */
  public void follow(Long userId, String chatType, Long threadId) {
    autoFollowOnSend(userId, chatType, threadId);
  }

  /** 取关（删行，连同游标） */
  public void unfollow(Long userId, String chatType, Long threadId) {
    threadFollowMapper.deleteByUserAndThread(userId, chatType, threadId, SpaceContext.requireSpaceId());
  }

  public boolean isFollowed(Long userId, String chatType, Long threadId) {
    return threadFollowMapper.getByUserAndThread(userId, chatType, threadId,
        SpaceContext.requireSpaceId()) != null;
  }

  /** 推进已读游标；lastReadReplyId 为 null 时 no-op；未关注（无行）时 UPDATE 影响 0 行即 no-op */
  public void advanceReadCursor(Long userId, String chatType, Long threadId, Long lastReadReplyId) {
    if (lastReadReplyId == null) {
      return;
    }
    threadFollowMapper.advanceReadCursor(userId, chatType, threadId, lastReadReplyId,
        SpaceContext.requireSpaceId());
  }

  /** 关注且有未读的消息列（含会话名标题；「新回复」悬停列表的未打开条目用） */
  public List<FollowUnreadModel> getUnreadFollowedThreads(Long userId) {
    List<FollowUnreadModel> rows = threadFollowMapper.getUnreadFollowedThreads(userId,
        SpaceContext.requireSpaceId());
    return FWList.isEmpty(rows) ? Collections.emptyList() : rows;
  }
}
