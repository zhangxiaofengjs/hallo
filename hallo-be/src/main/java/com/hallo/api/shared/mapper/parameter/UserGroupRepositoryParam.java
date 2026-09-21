package com.hallo.api.shared.mapper.parameter;

import lombok.Data;

@Data
public class UserGroupRepositoryParam {
  private Long groupId;
  private Long userId;
  private String groupUid;
}
