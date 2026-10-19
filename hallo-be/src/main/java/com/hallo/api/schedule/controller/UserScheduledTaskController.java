package com.hallo.api.schedule.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.schedule.dto.request.AddScheduledTaskRequest;
import com.hallo.api.schedule.dto.request.DeleteScheduledTaskRequest;
import com.hallo.api.schedule.dto.request.PreviewCronRequest;
import com.hallo.api.schedule.dto.request.UpdateScheduledTaskRequest;
import com.hallo.api.schedule.service.UserScheduledTaskService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

/**
 * 用户计划任务接口（限定当前登录用户自己的任务）
 *
 * @author zhangxiaofeng
 * @create 2026年10月16日
 */
@RestController
@RequestMapping("/api/schedule")
@SafeResponse
@RequiredArgsConstructor
public class UserScheduledTaskController {
  private final UserScheduledTaskService userScheduledTaskService;

  /**
   * 计划任务列表
   *
   * @param chatType  从哪个会话打开的一览：GROUP=群聊，USER=私聊；空则不限
   * @param targetUid 群聊时的群 uid（一览按它限定 c_target_id）
   */
  @GetMapping("/task/list")
  public HttpResponse listTasks(@RequestParam(required = false) String chatType,
      @RequestParam(required = false) String targetUid) {
    return HttpResponse.success(userScheduledTaskService.listTasks(chatType, targetUid));
  }

  /**
   * 新增计划任务
   */
  @PostMapping("/task/add")
  public HttpResponse addTask(@RequestBody AddScheduledTaskRequest request) {
    userScheduledTaskService.addTask(request);
    return HttpResponse.success(null);
  }

  /**
   * 修改计划任务（含启用/停用）
   */
  @PostMapping("/task/update")
  public HttpResponse updateTask(@RequestBody UpdateScheduledTaskRequest request) {
    userScheduledTaskService.updateTask(request);
    return HttpResponse.success(null);
  }

  /**
   * 删除计划任务
   */
  @PostMapping("/task/delete")
  public HttpResponse deleteTask(@RequestBody DeleteScheduledTaskRequest request) {
    userScheduledTaskService.deleteTask(request.getId());
    return HttpResponse.success(null);
  }

  /**
   * 预览 Cron 接下来的触发时间，同时校验表达式是否合法
   */
  @PostMapping("/cron/preview")
  public HttpResponse previewCron(@RequestBody PreviewCronRequest request) {
    return HttpResponse.success(
        userScheduledTaskService.previewCron(request.getCronExpression(), request.getTimeZone()));
  }
}
