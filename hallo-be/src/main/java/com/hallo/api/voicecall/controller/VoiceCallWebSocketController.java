package com.hallo.api.voicecall.controller;

import java.security.Principal;

import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

import com.hallo.api.voicecall.dto.request.VoiceSignalRequest;
import com.hallo.api.voicecall.service.VoiceCallService;

import lombok.RequiredArgsConstructor;

/**
 * 语音通话 STOMP 信令接口
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Controller
@RequiredArgsConstructor
public class VoiceCallWebSocketController {
  private final VoiceCallService voiceCallService;

  @MessageMapping("/voice.offer")
  public void offer(VoiceSignalRequest request, Principal principal) {
    voiceCallService.handleOffer(request, principal.getName());
  }

  @MessageMapping("/voice.answer")
  public void answer(VoiceSignalRequest request, Principal principal) {
    voiceCallService.handleAnswer(request, principal.getName());
  }

  @MessageMapping("/voice.reject")
  public void reject(VoiceSignalRequest request, Principal principal) {
    voiceCallService.handleReject(request, principal.getName());
  }

  @MessageMapping("/voice.hangup")
  public void hangup(VoiceSignalRequest request, Principal principal) {
    voiceCallService.handleHangup(request, principal.getName());
  }
}
