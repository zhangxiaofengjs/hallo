package com.hallo.api.auth.dto.request;

import lombok.Data;

@Data
public class RegisterRequest {
  private String account;
  private String nickname;
  private String password;
  private String mail;
}
