package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserMessageRepositoryParam;

/**
 * @author zhouzhichao
 */
@Mapper
public interface UserMessageRepositoryMapper {
  void add(MessageRepositoryModel m);

  /** 更新单条消息状态（撤回等） */
  int updateStatus(@Param("id") Long id, @Param("status") Integer status, @Param("spaceId") Long spaceId);

  /** 标记某会话消息已读（仅更新当前未读的消息） */
  int updateRead(@Param("fromId") Long fromId, @Param("toId") Long toId, @Param("read") Integer read,
      @Param("spaceId") Long spaceId);

  /** 按会话分页查询消息列表（forward=false 时从最新端倒序取） */
  List<MessageRepositoryModel> getMessageList(UserMessageRepositoryParam parameter);

  /** 单聊未读数（单表 t_user_message：收件人是自己、未读、正常状态、主会话消息） */
  Long countUnread(@Param("userId") Long userId, @Param("spaceId") Long spaceId);

  /** 批量统计根消息回复数（c_status=0，撤回的回复不计入）；userId 用于计算未读（关注者 + 比已读游标更新的他人回复） */
  List<ReplyCountModel> getReplyCounts(@Param("rootIds") List<Long> rootIds,
      @Param("userId") Long userId, @Param("spaceId") Long spaceId);

  boolean hasActiveReplies(@Param("rootId") Long rootId);

  /** 批量取根消息最近回复参与者（每个消息列最多 3 个，按最近回复倒序） */
  List<ThreadParticipantModel> getThreadParticipants(@Param("rootIds") List<Long> rootIds,
      @Param("spaceId") Long spaceId);
}
