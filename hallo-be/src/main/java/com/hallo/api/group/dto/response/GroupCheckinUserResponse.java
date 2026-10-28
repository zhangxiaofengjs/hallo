package com.hallo.api.group.dto.response;

import lombok.Data;

/**
 * 群签到成员响应（详情弹窗两列名单用）
 *
 * @author wangyuqing
 * @date 2026/10/20
 */
@Data
public class GroupCheckinUserResponse {
  private String uid;
  private String nickname;
  private String avatar;
}
