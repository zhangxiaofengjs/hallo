package com.hallo.api.voicecall.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.voicecall.dto.request.InitiateVoiceCallRequest;
import com.hallo.api.voicecall.dto.response.RecentVoiceCallResponse;
import com.hallo.api.voicecall.service.VoiceCallService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

/**
 * 语音通话 REST 接口
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@RestController
@RequestMapping("/api/voice-call")
@SafeResponse
@RequiredArgsConstructor
public class VoiceCallController {
  private final VoiceCallService voiceCallService;

  /**
   * 发起通话
   */
  @PostMapping("/initiate")
  public HttpResponse initiate(@RequestBody InitiateVoiceCallRequest request) {
    return HttpResponse.success(voiceCallService.initiate(request));
  }

  /**
   * 查询进行中的通话
   */
  @GetMapping("/active")
  public HttpResponse active() {
    return HttpResponse.success(voiceCallService.getActive());
  }

  /**
   * 查询与指定对端最近的通话记录
   */
  @GetMapping("/recent")
  public HttpResponse recent(@RequestParam String peerUid) {
    List<RecentVoiceCallResponse> list = voiceCallService.getRecent(peerUid);
    return HttpResponse.success(list);
  }
}
