package com.hallo.api.auth.dto.response;

import java.util.List;

import com.hallo.api.common.dto.User;

import lombok.Data;
import lombok.experimental.Accessors;

/**
 *
 * @author zhangxiaofeng
 * @create 2025年10月11日 14:54:07
 */
@Data
@Accessors(chain = true)
public class UserLogin {
  private String token;
  private User user;
  /** 本人加入的全部空间 */
  private List<LoginSpace> spaces;
  /** 本次登录的激活空间：请求 spaceUid 仍有效则沿用，否则为列表第一个 */
  private String activeSpaceUid;
}
