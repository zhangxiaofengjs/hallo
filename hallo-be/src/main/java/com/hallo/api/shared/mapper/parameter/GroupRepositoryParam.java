package com.hallo.api.shared.mapper.parameter;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
@Accessors(chain = true)
public class GroupRepositoryParam {
  private Long id;
  private String uid;
  private Long spaceId;
}
