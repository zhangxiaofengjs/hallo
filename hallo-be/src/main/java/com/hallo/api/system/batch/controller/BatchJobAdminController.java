package com.hallo.api.system.batch.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.system.batch.controller.request.BatchJobSetEnabledRequest;
import com.hallo.api.system.batch.controller.request.BatchJobTriggerRequest;
import com.hallo.api.system.batch.controller.request.BatchJobUpdateCronRequest;
import com.hallo.api.system.batch.controller.response.BatchJobAdminResponse;
import com.hallo.api.system.batch.service.BatchJobAdminService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

/**
 * 后台计划任务管理控制器
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@RestController
@RequestMapping("/api/system/batch/job")
@SafeResponse
@RequiredArgsConstructor
public class BatchJobAdminController {

  private final BatchJobAdminService batchJobAdminService;

  /**
   * 任务列表（定义表任务 + 调度器中动态加入的任务）
   */
  @GetMapping("/list")
  public HttpResponse list(
      @RequestParam(required = false, defaultValue = "false") boolean includeUserTask) {
    List<BatchJobAdminResponse> jobs = batchJobAdminService.listJobs(includeUserTask);
    return HttpResponse.success(jobs);
  }

  /**
   * 启用/停用任务
   */
  @PostMapping("/enabled")
  public HttpResponse setEnabled(@RequestBody BatchJobSetEnabledRequest request) {
    batchJobAdminService.setEnabled(request.getJobName(), request.getJobGroup(), request.isEnabled());
    return HttpResponse.success(null);
  }

  /**
   * 更新任务 Cron 表达式（仅定义表任务）
   */
  @PostMapping("/cron")
  public HttpResponse updateCron(@RequestBody BatchJobUpdateCronRequest request) {
    batchJobAdminService.updateCron(request.getJobName(), request.getJobGroup(), request.getCronExpression());
    return HttpResponse.success(null);
  }

  /**
   * 手动触发任务执行
   */
  @PostMapping("/trigger")
  public HttpResponse trigger(@RequestBody BatchJobTriggerRequest request) {
    batchJobAdminService.triggerNow(request.getJobName(), request.getJobGroup());
    return HttpResponse.success(null);
  }
}
