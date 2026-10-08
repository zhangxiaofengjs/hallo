package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.util.MessageSearchText;
import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
import com.hallo.api.shared.mapper.UserMessageRepositoryMapper;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserMessageRepositoryParam;
import com.hallo.fw.context.SpaceContext;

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
    message.setSpaceId(SpaceContext.requireSpaceId());
    userMessageRepositoryMapper.add(message);
  }

  /**
   * 更新用户消息（撤回/已读）
   *
   * @param parameter
   * @return
   */
  /**
   * 更新单条消息状态（撤回等）
   *
   * @param id     消息ID
   * @param status 目标状态
   * @return 受影响行数
   */
  public int updateStatus(Long id, Integer status) {
    return userMessageRepositoryMapper.updateStatus(id, status, SpaceContext.requireSpaceId());
  }

  /**
   * 标记某会话消息已读（仅更新当前未读的消息）
   *
   * @param fromId 发送者ID
   * @param toId   接收者ID
   * @param read   目标已读状态
   * @return 受影响行数
   */
  public int updateRead(Long fromId, Long toId, Integer read) {
    return userMessageRepositoryMapper.updateRead(fromId, toId, read, SpaceContext.requireSpaceId());
  }

  /**
   * 根据ID获取消息
   *
   * @param id
   * @return
   */
  public MessageRepositoryModel getMessageById(Long id) {
    UserMessageRepositoryParam parameter = new UserMessageRepositoryParam();
    parameter.setId(id);
    parameter.setLimit(1);
    parameter.setSpaceId(SpaceContext.requireSpaceId());
    List<MessageRepositoryModel> list = userMessageRepositoryMapper.getMessageList(parameter);
    return list.size() != 1 ? null : list.get(0);
  }

  /**
   * 按会话查询消息列表
   *
   * @param parameter
   * @return
   */
  public List<MessageRepositoryModel> getMessageList(UserMessageRepositoryParam parameter) {
    parameter.setSpaceId(SpaceContext.requireSpaceId());
    return userMessageRepositoryMapper.getMessageList(parameter);
  }

  /**
   * 统计用户在当前空间的单聊未读总数（口径与会话列表一致）。
   */
  public long countUnread(Long userId) {
    Long count = userMessageRepositoryMapper.countUnread(userId, SpaceContext.requireSpaceId());
    return count == null ? 0 : count;
  }

  /**
   * 批量统计根消息回复数（c_status=0，撤回的回复不计入）
   *
   * @param rootIds
   * @return
   */
  public List<ReplyCountModel> getReplyCounts(List<Long> rootIds, Long userId) {
    return userMessageRepositoryMapper.getReplyCounts(rootIds, userId, SpaceContext.requireSpaceId());
  }

  public boolean hasActiveReplies(Long rootId) {
    return userMessageRepositoryMapper.hasActiveReplies(rootId);
  }

  /**
   * 批量取根消息最近回复参与者（每个消息列最多 3 个，按最近回复倒序）
   *
   * @param rootIds
   * @return
   */
  public List<ThreadParticipantModel> getThreadParticipants(List<Long> rootIds) {
    return userMessageRepositoryMapper.getThreadParticipants(rootIds, SpaceContext.requireSpaceId());
  }
}
