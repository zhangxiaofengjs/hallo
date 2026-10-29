package com.hallo.api.file.dto;

import lombok.Data;

/**
 * 新建文件夹 / 列目录的父目录参数。
 */
@Data
public class DocumentFolderRequest {
  /** 父节点 uid；空表示根目录 */
  private String parentUid;
  private String name;
}
