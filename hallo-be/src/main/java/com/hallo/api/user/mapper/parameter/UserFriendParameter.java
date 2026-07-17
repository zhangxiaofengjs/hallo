package com.hallo.api.user.mapper.parameter;

import lombok.Data;

/**
 * 
 * @author zhangxiaofeng
 * @date
 */
@Data
public class UserFriendParameter {
  private Integer userId;
  private Integer friendId;
  private String friendUid;
}
