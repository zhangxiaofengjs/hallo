package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.util.MessageSearchText;
import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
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
    if (message.getSearchText() == null) {
      message.setSearchText(MessageSearchText.build(message.getContent()));
    }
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

  /**
   * 根据ID获取消息
   *
   * @param id
   * @return
   */
  public MessageRepositoryModel getMessageById(Long id) {
    return userMessageRepositoryMapper.getMessageById(id);
  }

  /**
   * 按会话查询消息列表
   *
   * @param parameter
   * @return
   */
  public List<MessageRepositoryModel> getMessageList(MessageRepositoryParam parameter) {
    return userMessageRepositoryMapper.getMessageList(parameter);
  }

  /**
   * 批量统计根消息回复数（c_status=0，撤回的回复不计入）
   *
   * @param rootIds
   * @return
   */
  public List<ReplyCountModel> getReplyCounts(List<Long> rootIds, Long userId) {
    return userMessageRepositoryMapper.getReplyCounts(rootIds, userId);
  }

  /**
   * 批量取根消息最近回复参与者（每个消息列最多 3 个，按最近回复倒序）
   *
   * @param rootIds
   * @return
   */
  public List<ThreadParticipantModel> getThreadParticipants(List<Long> rootIds) {
    return userMessageRepositoryMapper.getThreadParticipants(rootIds);
  }
}
