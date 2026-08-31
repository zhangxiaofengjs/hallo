package com.hallo.api.screenshare.dto.request;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 屏幕分享信令请求（客户端 → 服务器）
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Data
@Accessors(chain = true)
public class ShareSignalRequest {
  /** 分享业务 UID */
  private String shareUid;
  /** 发送方 uid（字符串） */
  private String fromUid;
  /** 信令鉴权令牌 */
  private String shareToken;
  /** SDP（offer/answer 携带） */
  private String sdp;
  /** 是否因网络异常挂断 */
  private Boolean networkError;
}