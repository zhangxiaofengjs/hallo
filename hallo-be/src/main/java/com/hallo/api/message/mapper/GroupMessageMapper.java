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

  int upsertLastRead(@Param("groupId") Integer groupId, @Param("userId") Integer userId, @Param("lastReadMessageId") Long lastReadMessageId);

  Long getMaxMessageId(@Param("groupId") Integer groupId);
}
