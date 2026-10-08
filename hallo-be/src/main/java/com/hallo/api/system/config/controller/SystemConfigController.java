package com.hallo.api.system.config.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.system.config.dto.request.BotAvatarRequest;
import com.hallo.api.system.config.dto.request.SystemConfigRequest;
import com.hallo.api.system.config.service.SystemConfigService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/system/config")
@SafeResponse
@RequiredArgsConstructor
public class SystemConfigController {

  private final SystemConfigService systemConfigService;

  /**
   * 获取所有系统配置项列表（按分类分组）
   */
  @GetMapping("/list")
  public HttpResponse list() {
    return HttpResponse.success(systemConfigService.getGroupedAll());
  }

  /**
   * 更新配置项
   */
  @PostMapping("/updateBatch")
  public HttpResponse updateBatch(@RequestBody List<SystemConfigRequest> requests) {
    systemConfigService.updateBatch(requests);
    return HttpResponse.success(null);
  }

  /**
   * 获取 WebRTC ICE 服务器配置（本地 coturn + 公网备选，管理后台"通话设置"可改）
   */
  @GetMapping("/ice-config")
  public HttpResponse iceConfig() {
    return HttpResponse.success(systemConfigService.getIceServers());
  }

  /**
   * 获取可配置的消息表情反应集合（逗号分隔，管理后台可改）
   */
  @GetMapping("/reactions")
  public HttpResponse reactions() {
    return HttpResponse.success(systemConfigService.getReactions());
  }

  /**
   * 获取系统机器人当前头像
   */
  @GetMapping("/bot-avatar")
  public HttpResponse botAvatar() {
    return HttpResponse.success(systemConfigService.getBotAvatar());
  }

  /**
   * 更新系统机器人头像（默认头像文件名或自定义上传的 URL）
   */
  @PostMapping("/bot-avatar")
  public HttpResponse updateBotAvatar(@RequestBody BotAvatarRequest request) {
    systemConfigService.updateBotAvatar(request.getAvatar());
    return HttpResponse.success(null);
  }

  /**
   * 空间默认分配大小（字节），供空间配额为空时兜底展示
   */
  @GetMapping("/space-default-quota")
  public HttpResponse spaceDefaultQuota() {
    return HttpResponse.success(systemConfigService.getSpaceDefaultQuotaBytes());
  }
}
