package com.hallo.api.space.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class SpaceMembershipParam {
  private Long userId;
  private Long spaceId;
}
