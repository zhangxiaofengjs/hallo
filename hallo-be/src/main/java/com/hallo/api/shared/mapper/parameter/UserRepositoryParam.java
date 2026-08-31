package com.hallo.api.shared.mapper.parameter;

import lombok.Data;

/**
 * 
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
public class UserRepositoryParam {
  private Long id;
  private String uid;
  private String account;
  private String mail;
  private String nickname;
}
