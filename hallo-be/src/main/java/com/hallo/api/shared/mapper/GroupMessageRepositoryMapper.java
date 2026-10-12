package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupMessageRepositoryParam;

/**
 * @author zhouzhichao
 */
@Mapper
public interface GroupMessageRepositoryMapper {
  void add(MessageRepositoryModel m);

  int addLastRead(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("lastReadMessageId") Long lastReadMessageId);

  Long getMaxMessageId(@Param("groupId") Long groupId);

  /** 更新单条群消息状态（撤回等） */
  int updateStatus(@Param("id") Long id, @Param("status") Integer status);

  /**
   * 查询群内某条公告对应的公告消息ID
   */
  Long getAnnouncementMessageId(@Param("groupId") Long groupId, @Param("announcementId") Long announcementId);

  /** 按群分页查询消息列表（forward=false 时从最新端倒序取） */
  List<MessageRepositoryModel> getMessageList(GroupMessageRepositoryParam parameter);

  /**
   * 更新单条群消息的 content
   */
  int updateContent(@Param("id") Long id, @Param("content") List<MessageSegment> content,
      @Param("searchText") String searchText,
      @Param("updatedUserId") Long updatedUserId);

  /** 批量统计根消息回复数（c_status=0，撤回的回复不计入）；userId 用于计算未读（关注者 + 比已读游标更新的他人回复） */
  List<ReplyCountModel> getReplyCounts(@Param("rootIds") List<Long> rootIds,
      @Param("userId") Long userId);

  boolean hasActiveReplies(@Param("rootId") Long rootId);

  /** 批量取根消息最近回复参与者（每个消息列最多 3 个，按最近回复倒序） */
  List<ThreadParticipantModel> getThreadParticipants(@Param("rootIds") List<Long> rootIds);
}
