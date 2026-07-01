package com.hallo.api.auth.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.auth.dto.request.UserLoginRequest;
import com.hallo.api.auth.dto.response.UserLogin;
import com.hallo.api.auth.service.LoginService;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

/**
 * 
 * @author zhangxiaofeng
 * @create 2025年10月11日 14:05:21
 */
@RestController
@RequestMapping("/api")
@SafeResponse
@RequiredArgsConstructor
public class LoginController {
  private final LoginService loginService;

  /**
   * 登录
   * 
   * @param request
   * @return
   */
  @PostMapping("login")
  public HttpResponse login(@RequestBody UserLoginRequest request) {
    UserLogin res = loginService.login(request);
    return HttpResponse.success(res);
  }
}
