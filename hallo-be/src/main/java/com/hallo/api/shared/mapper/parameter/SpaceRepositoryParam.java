package com.hallo.api.shared.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class SpaceRepositoryParam {
  private Long id;
  private String uid;
  private String nameLike;
  private String inviteCode;
}
