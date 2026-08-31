package com.hallo.api.screenshare.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 屏幕分享信令事件（服务器 → 客户端，推送到 /user/{uid}/screenshare）
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Data
@Accessors(chain = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ShareSignalEvent {
  /** offer | answer | reject | hangup | cancel | missed */
  private String type;
  private String shareUid;
  private String sdp;
  private String shareToken;
  private Boolean networkError;
  /** 事件来源方 uid（offer 时为分享方 uid） */
  private String fromUid;
}