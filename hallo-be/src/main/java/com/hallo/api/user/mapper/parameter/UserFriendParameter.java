package com.hallo.api.user.mapper.parameter;

import lombok.Data;

/**
 * 
 * @author zhangxiaofeng
 * @date
 */
@Data
public class UserFriendParameter {
  private Long userId;
  private Long friendId;
  private String friendUid;
  private Integer excludeStatus;
}
