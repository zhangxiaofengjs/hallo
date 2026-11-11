package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 系统通知消息片段（通用通知载体）。
 *
 * <p>
 * 仅携带一段由发布方生成的展示文案 content，前端居中渲染为系统提示。
 *
 * @author zhangxiaofeng
 * @date 2026年08月27日
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("notice")
public class NoticeSegment extends MessageSegment {

  /** 展示文案（由发布方按场景生成） */
  private String content;

  @JsonIgnore
  @Override
  public String getAsText() {
    return content == null ? "" : content;
  }

  @JsonIgnore
  @Override
  public MessageSegmentType getType() {
    return MessageSegmentType.NOTICE;
  }
}
