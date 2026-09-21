package com.hallo.api.message.mapper.model;

import java.time.LocalDateTime;
import java.util.List;

import com.hallo.api.common.enums.UserType;
import com.hallo.api.common.vo.MessageSegment;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 消息模型
 *
 * @author zhangxiaofeng
 * @date 2025年10月02日 18:53:32
 */
@Data
@Accessors(chain = true)
public class MessageModel {
  private Long id;

  private UserType chatType;

  private Long fromId;
  private String fromUid;
  private String fromNickname;
  private String fromAvatar;

  private Long toId;
  private String toUid;
  private String toNickname;
  private String toAvatar;

  private List<MessageSegment> content;
  private String searchText;
  private Long threadId;
  private Integer status;
  private Integer read;
  private LocalDateTime timestamp;
  private Long createdUserId;
  private Long updatedUserId;
}
