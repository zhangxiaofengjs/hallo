package com.hallo.api.shared.mapper.model;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 组别
 * 
 * @author
 * @date
 */
@Data
@Accessors(chain = true)
public class GroupRepositoryModel {
  private Long id;
  private String uid;
  private String name;
  private String description;
  private String avatar;
  private Long createdUserId;
  private Long updatedUserId;
  private Long spaceId;
}
