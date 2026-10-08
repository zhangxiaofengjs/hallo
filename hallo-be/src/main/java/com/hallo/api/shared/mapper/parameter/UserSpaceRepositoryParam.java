package com.hallo.api.shared.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class UserSpaceRepositoryParam {
  private Long userId;
  private Long spaceId;
}
