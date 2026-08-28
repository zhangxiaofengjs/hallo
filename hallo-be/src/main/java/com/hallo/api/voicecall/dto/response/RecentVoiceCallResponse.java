package com.hallo.api.voicecall.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 最近通话记录响应
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RecentVoiceCallResponse {
  private String callUid;
  /** 通话状态码（0-6） */
  private int status;
  /** 结束原因：0-正常挂断 1-网络异常 */
  private Integer endReason;
  /** 通话时长（秒） */
  private Integer durationSeconds;
  /** 创建时间（ISO-8601 字符串） */
  private String createdTime;
}
