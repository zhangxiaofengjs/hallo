package com.hallo.api.message.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.message.mapper.model.MessageModel;
import com.hallo.api.message.mapper.parameter.MessageParameter;

/**
 * @author zhouzhichao
 */
@Mapper
public interface UserMessageMapper {
  List<MessageModel> getMessageList(MessageParameter parameter);

  void add(MessageModel m);

  int update(MessageParameter parameter);
}
