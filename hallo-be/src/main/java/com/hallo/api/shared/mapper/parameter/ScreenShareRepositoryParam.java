package com.hallo.api.shared.mapper.parameter;

import java.time.LocalDateTime;
import java.util.List;

import com.hallo.api.common.enums.ScreenShareStatus;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class ScreenShareRepositoryParam {
  private String uid;
  private Long userId;
  private Long peerId;
  private List<ScreenShareStatus> statusList;
  private LocalDateTime createdBefore;
  private LocalDateTime connectedBefore;
  private Integer limit;
  private Long spaceId;
}
