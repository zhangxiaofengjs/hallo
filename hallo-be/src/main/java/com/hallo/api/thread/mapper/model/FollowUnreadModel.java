package com.hallo.api.thread.mapper.model;

import java.util.List;

import com.hallo.api.common.vo.MessageSegment;

import lombok.Data;

/**
 * 关注且有未读的消息列行（「新回复」悬停列表的未打开条目用）
 */
@Data
public class FollowUnreadModel {
  /** 小写会话类型 user/group（前端 tab key 同域） */
  private String chatType;
  /** 消息列根消息 id */
  private Long threadId;
  /** 会话名（群聊=群名；单聊=会话对方昵称） */
  private String title;
  /** 根消息内容（悬停摘要与已打开 Tab 的 titleSuffix 同源，取根消息而非最新回复；前端 buildThreadTitleSuffix 生成摘要） */
  private List<MessageSegment> content;
  private Integer status;
}
