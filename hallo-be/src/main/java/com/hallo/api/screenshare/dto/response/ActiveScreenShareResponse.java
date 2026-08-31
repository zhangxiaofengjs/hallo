package com.hallo.api.screenshare.dto.response;

import com.hallo.api.common.dto.User;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 进行中屏幕分享响应
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ActiveScreenShareResponse {
  private String shareUid;
  /** 分享状态码（0-6） */
  private int status;
  private String shareToken;
  /** 对端用户 */
  private User peer;
}