package com.hallo.api.common.vo;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeName;
import com.hallo.api.common.enums.MessageSegmentType;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * 群签到卡片消息片段
 *
 * @author wangyuqing
 * @date 2026/10/20
 */
@Data
@NoArgsConstructor
@EqualsAndHashCode(callSuper = false)
@JsonTypeName("checkin")
public class CheckinSegment extends MessageSegment {

  /** 签到ID */
  private Long checkinId;

  /** 标题快照 */
  private String title;

  /** 说明快照（可空） */
  private String description;

  /** 截止时间快照（epoch 毫秒，可空） */
  private Long deadline;

  /** 状态 0-进行中 1-已结束 */
  private Integer status = 0;

  /** 已完成人数 */
  private Integer completedCount;

  /** 群成员总数 */
  private Integer totalCount;

  @JsonIgnore
  @Override
  public String getAsText() {
    return title == null || title.isBlank() ? "[签到]" : "[签到] " + title;
  }

  @JsonIgnore
  @Override
  public MessageSegmentType getType() {
    return MessageSegmentType.CHECKIN;
  }
}
