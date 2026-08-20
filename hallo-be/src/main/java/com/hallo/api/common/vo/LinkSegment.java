package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 链接消息片段
 *
 * @author shenshijia
 * @date 2026/08/18
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("link")
public class LinkSegment extends MessageSegment {

  /** 显示文字 */
  private String content;

  /** 跳转目标 URL */
  private String href;

  @Override
  public MessageSegmentType getType() {
    return MessageSegmentType.LINK;
  }
}
