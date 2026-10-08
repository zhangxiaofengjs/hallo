package com.hallo.api.auth.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.auth.dto.request.UserLoginRequest;
import com.hallo.api.auth.service.LoginService;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.auth.dto.request.SwitchSpaceRequest;
import com.hallo.fw.annotation.SafeResponse;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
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
  public HttpResponse login(@RequestBody UserLoginRequest request,
      HttpServletRequest httpRequest, HttpServletResponse response) {
    return HttpResponse.success(loginService.login(request, httpRequest, response));
  }

  @PostMapping("login/switch-space")
  public HttpResponse switchSpace(@Valid @RequestBody SwitchSpaceRequest request) {
    return HttpResponse.success(loginService.switchSpace(request));
  }
}
