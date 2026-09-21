package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.message.mapper.model.MessageReactionModel;
import com.hallo.api.shared.mapper.parameter.MessageReactionRepositoryParameter;

/**
 * 消息表情反应数据访问
 *
 * @author zhangxiaofeng
 */
@Mapper
public interface MessageReactionRepositoryMapper {
  /** 添加一条表情反应（已存在则忽略，靠 UNIQUE 约束去重） */
  void add(MessageReactionModel model);

  /** 删除一条表情反应 */
  int delete(@Param("userId") Long userId,
      @Param("chatType") UserType chatType,
      @Param("messageId") Long messageId,
      @Param("reaction") String reaction);

  /** 批量取消息表情反应（按 消息+表情 聚合：总数 count + 登录用户是否点过 myCount） */
  List<MessageReactionModel> getReactions(MessageReactionRepositoryParameter param);
}
