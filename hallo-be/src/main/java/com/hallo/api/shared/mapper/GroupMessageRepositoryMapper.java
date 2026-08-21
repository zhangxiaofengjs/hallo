package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.common.vo.MessageSegment;
import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.MessageRepositoryParam;

/**
 * @author zhouzhichao
 */
@Mapper
public interface GroupMessageRepositoryMapper {
  void add(MessageRepositoryModel m);

  int addLastRead(@Param("groupId") Long groupId, @Param("userId") Long userId,
      @Param("lastReadMessageId") Long lastReadMessageId);

  Long getMaxMessageId(@Param("groupId") Long groupId);

  /**
   * 动态更新群聊消息
   */
  int update(MessageRepositoryParam parameter);

  /**
   * 查询群内某条公告对应的公告消息ID
   */
  Long getAnnouncementMessageId(@Param("groupId") Long groupId, @Param("announcementId") Long announcementId);

  /**
   * 按 ID 查询单条群消息
   */
  MessageRepositoryModel getMessageById(@Param("id") Long id);

  /**
   * 更新单条群消息的 content
   */
  int updateContent(@Param("id") Long id, @Param("content") List<MessageSegment> content,
      @Param("updatedUserId") Long updatedUserId);
}
