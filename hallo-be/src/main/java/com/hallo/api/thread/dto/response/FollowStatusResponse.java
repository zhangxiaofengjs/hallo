package com.hallo.api.thread.dto.response;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 关注状态响应
 */
@Data
@AllArgsConstructor
public class FollowStatusResponse {
  private boolean followed;
}
