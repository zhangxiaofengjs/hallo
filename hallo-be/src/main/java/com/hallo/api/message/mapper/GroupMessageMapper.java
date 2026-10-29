package com.hallo.api.message.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.parameter.GroupMessageParameter;

/**
 * @author zhouzhichao
 */
@Mapper
public interface GroupMessageMapper {
  List<MessageModel> getMessageList(GroupMessageParameter parameter);

  /**
   * 查询某用户在某群组的最后已读消息ID
   */
  Long getLastReadMessageId(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("spaceId") Long spaceId);

  /**
   * 按关键词搜索当前用户加入的群消息（包含消息列回复）
   */
  List<MessageModel> searchByKeyword(@Param("keyword") String keyword,
      @Param("loginUserId") Long loginUserId,
      @Param("fromId") Long fromId,
      @Param("startTime") LocalDateTime startTime,
      @Param("endTime") LocalDateTime endTime,
      @Param("limit") int limit,
      @Param("spaceId") Long spaceId);

  /**
   * 取群聊中以某根消息为中心的上下文窗口（升序，前后按实际消息条数截取）
   */
  List<MessageModel> getContextWindow(@Param("groupId") Long groupId,
      @Param("loginUserId") Long loginUserId,
      @Param("targetId") Long targetId,
      @Param("beforeLimit") int beforeLimit,
      @Param("afterLimit") int afterLimit,
      @Param("spaceId") Long spaceId);

  /**
   * 取群聊某消息列内以某回复为中心的上下文窗口（升序，前后按实际回复条数截取）
   */
  List<MessageModel> getThreadContextWindow(@Param("groupId") Long groupId,
      @Param("loginUserId") Long loginUserId,
      @Param("rootId") Long rootId,
      @Param("targetId") Long targetId,
      @Param("beforeLimit") int beforeLimit,
      @Param("afterLimit") int afterLimit,
      @Param("spaceId") Long spaceId);
}
