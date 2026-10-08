package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;
import java.util.List;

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
public class MessageRepositoryModel {
  private Long id;
  private Long fromId;
  private Long toId;
  private List<MessageSegment> content;
  private String searchText;
  private Long threadId;
  private Integer status;
  private Integer read;
  private LocalDateTime timestamp;
  private Long createdUserId;
  private Long updatedUserId;
  private Long spaceId;
}
