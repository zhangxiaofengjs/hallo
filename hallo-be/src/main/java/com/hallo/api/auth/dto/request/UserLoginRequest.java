package com.hallo.api.auth.dto.request;

import lombok.Data;

/**
 * 用户登录请求
 *
 * @author zhangxiaofeng
 * @create 2025年10月11日 09:03:02
 */
@Data
public class UserLoginRequest {
  private String userToken;
  private String account;
  private String password;
  /** 前端记住的当前空间：仍是成员则登录后直接落回它，已被移出则回落到列表第一个 */
  private String spaceUid;
}