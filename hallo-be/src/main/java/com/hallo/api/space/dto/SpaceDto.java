package com.hallo.api.space.dto;

import com.hallo.api.common.enums.SpaceRoleType;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class SpaceDto {
  private Long spaceId;
  private String spaceUid;
  private String name;
  private String avatar;
  private SpaceRoleType role;
  private Integer unread;
}
