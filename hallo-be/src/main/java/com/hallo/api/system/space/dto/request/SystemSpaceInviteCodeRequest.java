package com.hallo.api.system.space.dto.request;

import lombok.Data;

@Data
public class SystemSpaceInviteCodeRequest {
  private String spaceUid;
  /** 有效期天数，不传默认 7 天 */
  private Integer expiresInDays;
}
