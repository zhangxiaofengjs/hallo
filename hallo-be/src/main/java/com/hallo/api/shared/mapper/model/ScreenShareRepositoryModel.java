package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.ScreenShareStatus;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 屏幕分享记录
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Data
@Accessors(chain = true)
public class ScreenShareRepositoryModel {
  private Long id;
  private String uid;
  private Long spaceId;
  private Long sharerId;
  private Long viewerId;
  private ScreenShareStatus status;
  private String shareToken;
  private LocalDateTime connectedTime;
  private LocalDateTime endedTime;
  private Integer durationSeconds;
  private Integer endReason;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
}
