package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;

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
  /** 空间邀请码：注册时填写后自动加入该空间 */
  private String inviteCode;
  /** 邀请码有效期截止时间 */
  private LocalDateTime inviteExpiresTime;
  private Long createdUserId;
  private Long updatedUserId;
}
