package com.hallo.api.voicecall.mapper.parameter;

import java.time.LocalDateTime;
import java.util.List;

import com.hallo.api.common.enums.VoiceCallStatus;

import lombok.Data;
import lombok.experimental.Accessors;

@Data
@Accessors(chain = true)
public class VoiceCallParameter {
  private String uid;
  private Long userId;
  private Long peerId;
  private List<VoiceCallStatus> statusList;
  private LocalDateTime createdBefore;
  private LocalDateTime connectedBefore;
  private Integer limit;
}
