package com.hallo.api.message.mapper.model;

import lombok.Data;

/**
 * 根消息回复数统计行
 */
@Data
public class ReplyCountModel {
  private Long rootId;
  private Integer replyCount;
  /** 未读：关注者且存在比已读游标更新的他人回复（非关注者恒 false；与 t_user_opening_thread 的 c_unread 同语义） */
  private Boolean unread;
}
