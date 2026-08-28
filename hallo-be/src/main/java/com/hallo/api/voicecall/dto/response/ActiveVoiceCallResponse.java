package com.hallo.api.voicecall.dto.response;

import com.hallo.api.common.dto.User;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 进行中通话响应
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActiveVoiceCallResponse {
  private String callUid;
  /** 通话状态码（0-6） */
  private int status;
  private String callToken;
  /** 对端用户 */
  private User peer;
}
