package com.hallo.api.screenshare.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 发起屏幕分享响应
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InitiateScreenShareResponse {
  /** 分享业务 UID */
  private String shareUid;
  /** 信令鉴权令牌（仅分享方获得） */
  private String shareToken;
  /** 观看方是否忙线 */
  private boolean calleeBusy;
}