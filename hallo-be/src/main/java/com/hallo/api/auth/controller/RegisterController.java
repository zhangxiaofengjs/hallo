package com.hallo.api.auth.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.auth.dto.request.RegisterRequest;
import com.hallo.api.auth.service.RegisterService;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.fw.annotation.SafeResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@SafeResponse
@RequiredArgsConstructor
public class RegisterController {
  private final RegisterService registerService;

  /**
   * 用户自注册
   * 
   * @param request
   * @return
   */
  @PostMapping("register")
  public HttpResponse register(@Valid @RequestBody RegisterRequest request) {
    registerService.register(request);
    return HttpResponse.success(null);
  }

  /**
   * 检查是否允许用户自注册
   * 
   * @return
   */
  @GetMapping("register-allow")
  public HttpResponse getRegisterAllow() {
    return HttpResponse.success(registerService.isRegisterAllowed());
  }
}
