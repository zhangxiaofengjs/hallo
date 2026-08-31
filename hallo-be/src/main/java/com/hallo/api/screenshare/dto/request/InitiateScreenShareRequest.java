package com.hallo.api.screenshare.dto.request;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 发起屏幕分享请求
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Data
@Accessors(chain = true)
public class InitiateScreenShareRequest {
  /** 观看方用户ID（t_user.c_id） */
  private Long viewerId;
}