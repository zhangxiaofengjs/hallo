package com.hallo.api.user.mapper.model;

import lombok.Data;

/**
 * 组别
 * 
 * @author
 * @date
 */
@Data
public class GroupModel {
  private Long id;
  private String uid;
  private String name;
  private String description;
  private String avatar;
  private Long createdUserId;
  private Long updatedUserId;
}
