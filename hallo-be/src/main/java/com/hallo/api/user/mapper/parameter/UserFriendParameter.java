package com.hallo.api.user.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 
 * @author zhangxiaofeng
 * @date
 */
@Data
@Accessors(chain = true)
public class UserFriendParameter {
  private Long userId;
  private Long friendId;
  private String friendUid;
  private Integer excludeStatus;
  private Long spaceId;
}
