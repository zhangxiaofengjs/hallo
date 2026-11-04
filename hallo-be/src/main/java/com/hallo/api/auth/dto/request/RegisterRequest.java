package com.hallo.api.auth.dto.request;

import com.hallo.fw.util.FWString;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RegisterRequest {
  @NotBlank(message = "账号不能为空")
  @Size(max = 50, message = "账号最多50个字符")
  private String account;

  @NotBlank(message = "昵称不能为空")
  @Size(max = 50, message = "昵称最多50个字符")
  private String nickname;

  @NotBlank(message = "密码不能为空")
  private String password;

  @NotBlank(message = "邮箱不能为空")
  @Pattern(regexp = FWString.REGEX_EMAIL, message = "邮箱格式不正确")
  private String mail;

  /** 空间邀请码（必填）：注册时自动加入对应空间（普通成员） */
  @NotBlank(message = "空间邀请码不能为空")
  @Pattern(regexp = "^[A-Za-z0-9]{6}$", message = "空间邀请码必须为6位字母或数字")
  private String spaceInviteCode;
}
