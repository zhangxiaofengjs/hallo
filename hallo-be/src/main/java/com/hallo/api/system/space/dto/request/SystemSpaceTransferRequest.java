package com.hallo.api.system.space.dto.request;

import lombok.Data;

@Data
public class SystemSpaceTransferRequest {
  private String spaceUid;
  /** 原空间拥有者 uid */
  private String fromUserUid;
  /** 受让目标成员 uid */
  private String toUserUid;
}