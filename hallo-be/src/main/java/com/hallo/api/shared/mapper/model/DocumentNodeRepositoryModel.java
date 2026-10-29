package com.hallo.api.shared.mapper.model;

import java.time.LocalDateTime;

import com.hallo.api.common.enums.DocumentNodeType;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 文档节点：文件夹(c_type=0)与文件条目(c_type=1)同表，c_path 为冗余物化路径。
 * <p>
 * 根节点约定：{@code c_parent_id IS NULL}，{@code c_path = "/" + c_uid}。一个空间允许多个根。
 */
@Data
@Accessors(chain = true)
public class DocumentNodeRepositoryModel {
  private Long id;
  private String uid;
  private Long spaceId;
  private DocumentNodeType type;
  private Long parentId;
  private String path;
  private String name;
  private Long fileId;
  /** 是否公开：true-空间所有成员可见；false-仅名单成员可见 */
  private Boolean publicVisible;
  private String deletedBatch;
  private LocalDateTime deletedTime;
  private Long createdUserId;
  private Long updatedUserId;
  private LocalDateTime createdTime;
  private LocalDateTime updatedTime;

  public boolean isFolder() {
    return DocumentNodeType.FOLDER == type;
  }

  public boolean isFile() {
    return DocumentNodeType.FILE == type;
  }

  public boolean isPublic() {
    return Boolean.TRUE.equals(publicVisible);
  }

  /** 回收站中的节点：有删除批次号即视为已删除，正常节点为 NULL。 */
  public boolean isDeleted() {
    return deletedBatch != null && !deletedBatch.isBlank();
  }

  public boolean isRoot() {
    return parentId == null;
  }
}
