package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.VoiceCallStatus;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 语音通话记录
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Data
@Accessors(chain = true)
public class VoiceCallRepositoryModel {
  private Long id;
  private String uid;
  private Long callerId;
  private Long calleeId;
  private VoiceCallStatus status;
  private String callToken;
  private LocalDateTime connectedTime;
  private LocalDateTime endedTime;
  private Integer durationSeconds;
  private Integer endReason;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
  private Long spaceId;
}
