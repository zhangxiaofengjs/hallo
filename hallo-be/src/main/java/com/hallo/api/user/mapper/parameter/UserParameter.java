package com.hallo.api.user.mapper.parameter;

import lombok.Data;

/**
 * 
 * @author zhangxiaofeng
 * @create 2025年9月28日 18:54:17
 */
@Data
public class UserParameter {
  private Integer id;
  private String uid;
  private String account;
  private String nickname;
  private Integer excludeUserId;
  private String keyword;
  private Integer excludeStatus;
}
