package com.hallo.api.voicecall.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 发起通话响应
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InitiateVoiceCallResponse {
  /** 通话业务 UID */
  private String callUid;
  /** 信令鉴权令牌（仅主叫获得） */
  private String callToken;
  /** 被叫是否忙线 */
  private boolean calleeBusy;
}
