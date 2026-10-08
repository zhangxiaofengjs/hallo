package com.hallo.api.shared.repository;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.message.mapper.model.MessageReactionModel;
import com.hallo.api.shared.mapper.MessageReactionRepositoryMapper;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

/**
 * 消息表情反应操作（每用户每消息每表情一条）
 *
 * @author zhangxiaofeng
 */
@Repository
@RequiredArgsConstructor
public class MessageReactionRepository {
  private final MessageReactionRepositoryMapper messageReactionRepositoryMapper;

  /** 添加一条表情反应（已存在则忽略） */
  public void add(MessageReactionModel model) {
    messageReactionRepositoryMapper.add(model);
  }

  /** 删除一条表情反应 */
  public int delete(Long userId, UserType chatType, Long messageId, String reaction) {
    return messageReactionRepositoryMapper.delete(userId, chatType, messageId, reaction,
        SpaceContext.requireSpaceId());
  }
}
