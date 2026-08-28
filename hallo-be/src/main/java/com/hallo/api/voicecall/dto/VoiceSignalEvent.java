package com.hallo.api.voicecall.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 语音信令事件（服务器 → 客户端，推送到 /user/{uid}/voice）
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class VoiceSignalEvent {
  /** offer | answer | reject | hangup | cancel | missed */
  private String type;
  private String callUid;
  private String sdp;
  private String callToken;
  private Boolean networkError;
  /** 事件来源方 uid（offer 时为主叫 uid） */
  private String fromUid;
}
