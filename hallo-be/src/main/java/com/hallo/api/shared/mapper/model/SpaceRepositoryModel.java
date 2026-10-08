package com.hallo.api.shared.mapper.model;

import lombok.Data;

@Data
public class SpaceRepositoryModel {
  private Long id;
  private String uid;
  private String name;
  private String avatar;
  private String description;
  private Long quotaBytes;
  private Long usedFileBytes;
  private Long usedDbBytes;
  private Boolean locked;
  private Long createdUserId;
  private Long updatedUserId;
}
