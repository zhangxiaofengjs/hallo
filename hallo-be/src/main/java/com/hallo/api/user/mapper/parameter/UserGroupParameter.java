package com.hallo.api.user.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 
 * @author
 * @date
 */
@Data
@Accessors(chain = true)
public class UserGroupParameter {
  private Long userId;
  private String uid;
  private Long spaceId;
}
