package com.hallo.api.file.dto;

import java.time.LocalDateTime;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 文件库节点：文件夹与文件同构，前端按 type 区分。
 */
@Data
@Accessors(chain = true)
public class DocumentNodeInfo {
  private String uid;
  private String parentUid;
  /** 0-文件夹, 1-文件 */
  private Integer type;
  private String name;
  /** 物理文件 uid（仅文件） */
  private String fileUid;
  private Long fileSize;
  private String mimeType;
  /** 是否空间所有成员可见 */
  private Boolean publicVisible;
  private Long createdUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;
  /** 非空表示在回收站 */
  private String deletedBatch;
  private LocalDateTime deletedTime;
}
