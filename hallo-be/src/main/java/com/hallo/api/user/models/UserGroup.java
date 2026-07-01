package com.hallo.api.user.models;

import java.util.List;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserGroupType;

import lombok.Data;

/**
 * 
 * @author
 * @date
 */
@Data
public class UserGroup {
  private UserGroupType type;
  private List<User> users;
}
