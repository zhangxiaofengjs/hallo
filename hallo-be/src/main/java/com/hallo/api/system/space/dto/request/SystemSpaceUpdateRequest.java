package com.hallo.api.system.space.dto.request;

import lombok.Data;

@Data
public class SystemSpaceUpdateRequest {
  private String spaceUid;
  private String name;
  private String avatar;
  private String description;
  /** 分配空间大小(字节)，NULL=用全局默认 */
  private Long quotaBytes;
  private Boolean locked;
}
