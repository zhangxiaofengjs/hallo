package com.hallo.api.screenshare.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.screenshare.dto.request.InitiateScreenShareRequest;
import com.hallo.api.screenshare.service.ScreenShareService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

/**
 * 屏幕分享 REST 接口
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@RestController
@RequestMapping("/api/screen-share")
@SafeResponse
@RequiredArgsConstructor
public class ScreenShareController {
  private final ScreenShareService screenShareService;

  /** 发起屏幕分享 */
  @PostMapping("/initiate")
  public HttpResponse initiate(@RequestBody InitiateScreenShareRequest request) {
    return HttpResponse.success(screenShareService.initiate(request));
  }

  /** 查询进行中的屏幕分享 */
  @GetMapping("/active")
  public HttpResponse active() {
    return HttpResponse.success(screenShareService.getActive());
  }
}