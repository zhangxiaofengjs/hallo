package com.hallo.api.voicecall.dto.request;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 发起通话请求
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Data
@Accessors(chain = true)
public class InitiateVoiceCallRequest {
  /** 被叫用户ID（t_user.c_id） */
  private Long calleeId;
}
