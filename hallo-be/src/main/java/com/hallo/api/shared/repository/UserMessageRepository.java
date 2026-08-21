package com.hallo.api.shared.repository;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.UserMessageRepositoryMapper;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.MessageRepositoryParam;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserMessageRepository {
  private final UserMessageRepositoryMapper userMessageRepositoryMapper;

  /**
   * 添加用户消息
   *
   * @param message
   */
  public void add(MessageRepositoryModel message) {
    userMessageRepositoryMapper.add(message);
  }

  /**
   * 更新用户消息（撤回/已读）
   *
   * @param parameter
   * @return
   */
  public int update(MessageRepositoryParam parameter) {
    return userMessageRepositoryMapper.update(parameter);
  }
}
