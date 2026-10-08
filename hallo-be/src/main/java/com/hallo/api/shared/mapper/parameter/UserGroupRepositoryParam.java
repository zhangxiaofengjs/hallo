package com.hallo.api.shared.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class UserGroupRepositoryParam {
  private Long groupId;
  private Long userId;
  private String groupUid;
  private Long spaceId;
}
