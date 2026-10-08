package com.hallo.api.system.space.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class SystemSpaceMemberParam {
  private Long spaceId;
  private Long userId;
}
