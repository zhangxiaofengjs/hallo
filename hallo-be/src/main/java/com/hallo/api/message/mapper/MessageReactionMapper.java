package com.hallo.api.message.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.message.mapper.model.MessageReactionModel;

/** 消息表情反应查询 */
@Mapper
public interface MessageReactionMapper {
  /** 批量查询消息表情及标记用户 */
  List<MessageReactionModel> getReactions(@Param("messageIds") List<Long> messageIds,
      @Param("chatType") UserType chatType, @Param("spaceId") Long spaceId);
}
