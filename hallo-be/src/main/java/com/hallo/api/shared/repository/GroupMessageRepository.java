package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.common.util.MessageSearchText;
import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
import com.hallo.api.shared.mapper.GroupMessageRepositoryMapper;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupMessageRepositoryParam;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class GroupMessageRepository {
  private final GroupMessageRepositoryMapper groupMessageRepositoryMapper;

  /**
   * 添加群消息
   *
   * @param message
   */
  public void add(MessageRepositoryModel message) {
    if (message.getSearchText() == null) {
      message.setSearchText(MessageSearchText.build(message.getContent()));
    }
    message.setSpaceId(SpaceContext.requireSpaceId());
    groupMessageRepositoryMapper.add(message);
  }

  /**
   * 更新某用户在群聊中的最后已读消息游标
   *
   * @param groupId
   * @param userId
   * @param lastReadMessageId
   * @return
   */
  public int addLastRead(Long groupId, Long userId, Long lastReadMessageId) {
    return groupMessageRepositoryMapper.addLastRead(groupId, userId, lastReadMessageId,
        SpaceContext.requireSpaceId());
  }

  /**
   * 查询群内最新消息ID
   *
   * @param groupId
   * @return
   */
  public Long getMaxMessageId(Long groupId) {
    return groupMessageRepositoryMapper.getMaxMessageId(groupId, SpaceContext.requireSpaceId());
  }

  /**
   * 用户在群内的已读游标（无记录返回 null）。
   */
  public Long getLastReadMessageId(Long groupId, Long userId) {
    return groupMessageRepositoryMapper.getLastReadMessageId(groupId, userId, SpaceContext.requireSpaceId());
  }

  /**
   * 群内游标之后的未读数（口径与会话列表一致）。
   */
  public long countUnreadAfter(Long groupId, Long lastReadId) {
    Long count = groupMessageRepositoryMapper.countUnreadAfter(groupId, lastReadId,
        SpaceContext.requireSpaceId());
    return count == null ? 0 : count;
  }

  /**
   * 更新单条群消息状态（撤回等）
   *
   * @param id     消息ID
   * @param status 目标状态
   * @return 受影响行数
   */
  public int updateStatus(Long id, Integer status) {
    return groupMessageRepositoryMapper.updateStatus(id, status, SpaceContext.requireSpaceId());
  }

  /**
   * 查询群内某条公告对应的公告消息ID
   *
   * @param groupId
   * @param announcementId
   * @return
   */
  public Long getAnnouncementMessageId(Long groupId, Long announcementId) {
    return groupMessageRepositoryMapper.getAnnouncementMessageId(groupId, announcementId,
        SpaceContext.requireSpaceId());
  }

  /**
   * 查询群内某条签到对应的签到消息ID
   *
   * @param groupId
   * @param checkinId
   * @return
   */
  public Long getCheckinMessageId(Long groupId, Long checkinId) {
    return groupMessageRepositoryMapper.getCheckinMessageId(groupId, checkinId,
        SpaceContext.requireSpaceId());
  }

  /**
   * 根据ID获取消息
   *
   * @param id
   * @return
   */
  public MessageRepositoryModel getMessageById(Long id) {
    GroupMessageRepositoryParam parameter = new GroupMessageRepositoryParam();
    parameter.setId(id);
    parameter.setLimit(1);
    parameter.setSpaceId(SpaceContext.requireSpaceId());
    List<MessageRepositoryModel> list = groupMessageRepositoryMapper.getMessageList(parameter);
    return list.size() != 1 ? null : list.get(0);
  }

  /**
   * 按群查询消息列表
   *
   * @param parameter
   * @return
   */
  public List<MessageRepositoryModel> getMessageList(GroupMessageRepositoryParam parameter) {
    parameter.setSpaceId(SpaceContext.requireSpaceId());
    return groupMessageRepositoryMapper.getMessageList(parameter);
  }

  /**
   * 更新单条群消息的 content
   *
   * @param id
   * @param content
   * @param updatedUserId
   * @return
   */
  public int updateContent(Long id, List<MessageSegment> content, Long updatedUserId) {
    String searchText = MessageSearchText.build(content);
    return groupMessageRepositoryMapper.updateContent(id, content, searchText, updatedUserId,
        SpaceContext.requireSpaceId());
  }

  /**
   * 批量统计根消息回复数（c_status=0，撤回的回复不计入）
   *
   * @param rootIds
   * @return
   */
  public List<ReplyCountModel> getReplyCounts(List<Long> rootIds, Long userId) {
    return groupMessageRepositoryMapper.getReplyCounts(rootIds, userId, SpaceContext.requireSpaceId());
  }

  public boolean hasActiveReplies(Long rootId) {
    return groupMessageRepositoryMapper.hasActiveReplies(rootId);
  }

  /**
   * 批量取根消息最近回复参与者（每个消息列最多 3 个，按最近回复倒序）
   *
   * @param rootIds
   * @return
   */
  public List<ThreadParticipantModel> getThreadParticipants(List<Long> rootIds) {
    return groupMessageRepositoryMapper.getThreadParticipants(rootIds, SpaceContext.requireSpaceId());
  }
}
