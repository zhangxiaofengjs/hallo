package com.hallo.api.shared.mapper.parameter;

import java.util.List;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 * 
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
@Accessors(chain = true)
public class UserRepositoryParam {
  private Long id;
  private String uid;
  private String account;
  private String mail;
  private String nickname;
  private List<Long> ids;
  private Long excludeUserId;
  private Integer excludeStatus;
  private String keyword;
}
