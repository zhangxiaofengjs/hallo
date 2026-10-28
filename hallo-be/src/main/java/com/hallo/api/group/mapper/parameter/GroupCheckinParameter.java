package com.hallo.api.group.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class GroupCheckinParameter {
  private Long id;
  private Long spaceId;
  private Long groupId;
  private Long userId;
  private Integer status;
  private Integer offset;
  private Integer limit;
}
