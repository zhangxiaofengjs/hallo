package com.hallo.api.shared.mapper.parameter;

import java.util.List;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 文件查询参数
 *
 * @author shenshijia
 * @date 2026/07/17
 */
@Data
@Accessors(chain = true)
public class FileRepositoryParam {
  private Long id;
  private List<Long> ids;
  private List<String> uids;
  private Long userId;
  private String relativePath;
  private Long spaceId;
}