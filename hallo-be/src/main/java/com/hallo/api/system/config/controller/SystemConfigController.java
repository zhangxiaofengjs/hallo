package com.hallo.api.system.config.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;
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
   * 获取所有系统配置项列表
   */
  @GetMapping("/list")
  public HttpResponse list() {
    List<SystemConfigRepositoryModel> configs = systemConfigService.getAll();
    return HttpResponse.success(configs);
  }

  /**
   * 更新配置项
   */
  @PostMapping("/update")
  public HttpResponse update(@RequestBody SystemConfigRequest request) {
    systemConfigService.update(request);
    return HttpResponse.success(null);
  }
}
