package com.hallo.api.voicecall.dto.request;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 语音信令请求（客户端 → 服务器）
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Data
@Accessors(chain = true)
public class VoiceSignalRequest {
  /** 通话业务 UID */
  private String callUid;
  /** 发送方 uid（字符串） */
  private String fromUid;
  /** 信令鉴权令牌 */
  private String callToken;
  /** SDP（offer/answer 携带） */
  private String sdp;
  /** 是否因网络异常挂断 */
  private Boolean networkError;
}
