package com.hallo.api.thread.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.hallo.api.thread.mapper.UserOpeningThreadMapper;
import com.hallo.api.thread.mapper.model.UserOpeningThreadModel;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

/**
 * 消息列 Tab 持久化服务（t_user_opening_thread）
 */
@Service
@RequiredArgsConstructor
public class UserOpeningThreadService {

  private final UserOpeningThreadMapper userOpeningThreadMapper;

  /** 我的消息列 Tab 列表（按 c_id 升序） */
  public List<UserOpeningThreadModel> list(Long userId) {
    List<UserOpeningThreadModel> list = userOpeningThreadMapper.getListByUser(userId,
        SpaceContext.requireSpaceId());
    return FWList.isEmpty(list) ? FWList.create() : list;
  }

  /** 打开消息列：INSERT ON CONFLICT DO NOTHING 后查回，天然去重 */
  public UserOpeningThreadModel open(Long userId, String chatType, Long threadId) {
    UserOpeningThreadModel model = new UserOpeningThreadModel()
        .setUserId(userId)
        .setChatType(chatType)
        .setThreadId(threadId)
        .setCreatedUserId(userId)
        .setUpdatedUserId(userId);
    userOpeningThreadMapper.add(model.setSpaceId(SpaceContext.requireSpaceId()));
    UserOpeningThreadModel saved = userOpeningThreadMapper.getByUserAndThread(userId, chatType, threadId,
        SpaceContext.requireSpaceId());
    if (saved == null) {
      BizException.throwException("打开消息列失败");
    }
    return saved;
  }

  /** 关闭单个 Tab */
  public void close(Long userId, String chatType, Long threadId) {
    userOpeningThreadMapper.deleteByUserAndThread(userId, chatType, threadId, SpaceContext.requireSpaceId());
  }

  /** 关闭全部 Tab */
  public void closeAll(Long userId) {
    userOpeningThreadMapper.deleteAllByUser(userId, SpaceContext.requireSpaceId());
  }
}
