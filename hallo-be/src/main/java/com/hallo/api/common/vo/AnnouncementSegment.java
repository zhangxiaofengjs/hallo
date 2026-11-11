package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 群公告卡片消息片段
 *
 * @author wangyuqing
 * @date 2026/08/13
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("announcement")
public class AnnouncementSegment extends MessageSegment {

  /** 公告ID */
  private Long announcementId;

  /** 公告内容快照（公告删除后卡片仍展示原文） */
  private String content;

  /** 公告是否已删除 0-否 1-是 */
  private Integer deleted = 0;

  @JsonIgnore
  @Override
  public String getAsText() {
    return content == null || content.isBlank() ? "[公告]" : "[公告] " + content;
  }

  @JsonIgnore
  @Override
  public MessageSegmentType getType() {
    return MessageSegmentType.ANNOUNCEMENT;
  }
}