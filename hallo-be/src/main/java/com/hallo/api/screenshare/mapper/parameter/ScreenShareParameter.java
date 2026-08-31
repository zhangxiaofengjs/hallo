package com.hallo.api.screenshare.mapper.parameter;

import java.time.LocalDateTime;
import java.util.List;

import com.hallo.api.common.enums.ScreenShareStatus;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class ScreenShareParameter {
  private String uid;
  private Long userId;
  private Long peerId;
  private List<ScreenShareStatus> statusList;
  private LocalDateTime createdBefore;
  private LocalDateTime connectedBefore;
  private Integer limit;
}