package com.hallo.api.message.mapper;

import java.time.LocalDateTime;
import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.parameter.UserMessageParameter;

/**
 * @author zhouzhichao
 */
@Mapper
public interface UserMessageMapper {
  List<MessageModel> getMessageList(UserMessageParameter parameter);

  /**
   * 按关键词搜索当前用户参与的单聊消息（包含消息列回复）
   */
  List<MessageModel> searchByKeyword(@Param("keyword") String keyword,
      @Param("loginUserId") Long loginUserId,
      @Param("fromId") Long fromId,
      @Param("startTime") LocalDateTime startTime,
      @Param("endTime") LocalDateTime endTime,
      @Param("limit") int limit,
      @Param("spaceId") Long spaceId);

  /**
   * 取单聊中以某根消息为中心的上下文窗口（升序，前后按实际消息条数截取）
   */
  List<MessageModel> getContextWindow(@Param("loginUserId") Long loginUserId,
      @Param("peerId") Long peerId,
      @Param("targetId") Long targetId,
      @Param("beforeLimit") int beforeLimit,
      @Param("afterLimit") int afterLimit,
      @Param("spaceId") Long spaceId);

  /**
   * 取单聊某消息列内以某回复为中心的上下文窗口（升序，前后按实际回复条数截取）
   */
  List<MessageModel> getThreadContextWindow(@Param("loginUserId") Long loginUserId,
      @Param("rootId") Long rootId,
      @Param("targetId") Long targetId,
      @Param("beforeLimit") int beforeLimit,
      @Param("afterLimit") int afterLimit,
      @Param("spaceId") Long spaceId);
}
