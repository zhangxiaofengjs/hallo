package com.hallo.api.message.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.parameter.MessageParameter;

/**
 * @author zhouzhichao
 */
@Mapper
public interface GroupMessageMapper {
  List<MessageModel> getMessageList(MessageParameter parameter);

  void add(MessageModel m);

  int addLastRead(@Param("groupId") Integer groupId, @Param("userId") Integer userId,
      @Param("lastReadMessageId") Long lastReadMessageId);

  Long getMaxMessageId(@Param("groupId") Integer groupId);

  /**
   * 动态更新群聊消息
   */
  int update(MessageParameter parameter);

  /**
   * 查询某用户在某群组的最后已读消息ID
   */
  Long getLastReadMessageId(@Param("groupId") Integer groupId, @Param("userId") Integer userId);
}
