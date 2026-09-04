package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.message.mapper.model.ReplyCountModel;
import com.hallo.api.message.mapper.model.ThreadParticipantModel;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.MessageRepositoryParam;

/**
 * @author zhouzhichao
 */
@Mapper
public interface UserMessageRepositoryMapper {
  void add(MessageRepositoryModel m);

  int update(MessageRepositoryParam parameter);

  /** 按会话分页查询消息列表（forward=false 时从最新端倒序取） */
  List<MessageRepositoryModel> getMessageList(MessageRepositoryParam parameter);

  /** 按 id 取单条消息（不过滤状态，撤回消息同样可取） */
  MessageRepositoryModel getMessageById(@Param("id") Long id);

  /** 批量统计根消息回复数（c_status=0，撤回的回复不计入）；userId 用于计算未读（关注者 + 比已读游标更新的他人回复） */
  List<ReplyCountModel> getReplyCounts(@Param("rootIds") List<Long> rootIds,
      @Param("userId") Long userId);

  /** 批量取根消息最近回复参与者（每个消息列最多 3 个，按最近回复倒序） */
  List<ThreadParticipantModel> getThreadParticipants(@Param("rootIds") List<Long> rootIds);
}
