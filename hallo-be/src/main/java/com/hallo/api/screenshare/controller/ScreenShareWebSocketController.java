package com.hallo.api.screenshare.controller;

import java.security.Principal;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

import com.hallo.api.screenshare.dto.request.ShareSignalRequest;
import com.hallo.api.screenshare.service.ScreenShareService;

import lombok.RequiredArgsConstructor;

/**
 * 屏幕分享 STOMP 信令接口
 *
 * @author zhangxiaofeng
 * @create 2026年08月28日
 */
@Controller
@RequiredArgsConstructor
public class ScreenShareWebSocketController {
  private final ScreenShareService screenShareService;

  @MessageMapping("/share.offer")
  public void offer(ShareSignalRequest request, Principal principal) {
    screenShareService.handleOffer(request, principal.getName());
  }

  @MessageMapping("/share.answer")
  public void answer(ShareSignalRequest request, Principal principal) {
    screenShareService.handleAnswer(request, principal.getName());
  }

  @MessageMapping("/share.reject")
  public void reject(ShareSignalRequest request, Principal principal) {
    screenShareService.handleReject(request, principal.getName());
  }

  @MessageMapping("/share.hangup")
  public void hangup(ShareSignalRequest request, Principal principal) {
    screenShareService.handleHangup(request, principal.getName());
  }
}