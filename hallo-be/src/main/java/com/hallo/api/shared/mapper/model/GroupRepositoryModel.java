package com.hallo.api.shared.mapper.model;

import lombok.Data;

/**
 * 组别
 * 
 * @author
 * @date
 */
@Data
public class GroupRepositoryModel {
  private Integer id;
  private String uid;
  private String name;
  private String description;
  private String avatar;
  private Integer createdUserId;
  private Integer updatedUserId;
}
