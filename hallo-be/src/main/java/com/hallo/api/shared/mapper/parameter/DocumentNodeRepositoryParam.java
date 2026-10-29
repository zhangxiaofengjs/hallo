package com.hallo.api.shared.mapper.parameter;

import java.util.List;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 文档节点查询参数。
 */
@Data
@Accessors(chain = true)
public class DocumentNodeRepositoryParam {
  private Long spaceId;
  private Long id;
  private String uid;
  /** 批量按 uid 查（受限判定取祖先链用） */
  private List<String> uids;
  private Long parentId;
  /** 只查根节点（c_parent_id IS NULL） */
  private Boolean rootOnly;
  private Long fileId;
  /** true-只看回收站；false-只看正常节点；null-不限 */
  private Boolean deleted;
  /** 同一父目录下的精确名称匹配（忽略大小写），用于重名判定 */
  private String name;
  /** 名称模糊匹配（忽略大小写的子串），用于目录内关键词过滤 */
  private String nameLike;
  /** 子树查询：路径等于或位于该前缀之下 */
  private String pathPrefix;
  /** 删除批次号 */
  private String batch;
}
