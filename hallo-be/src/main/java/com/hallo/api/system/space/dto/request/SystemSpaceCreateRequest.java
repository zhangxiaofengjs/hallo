package com.hallo.api.system.space.dto.request;

import lombok.Data;

@Data
public class SystemSpaceCreateRequest {
  private String name;
  private String avatar;
  private String description;
  private Long quotaBytes;
}
