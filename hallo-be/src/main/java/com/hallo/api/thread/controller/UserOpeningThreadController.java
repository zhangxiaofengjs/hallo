package com.hallo.api.thread.controller;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.thread.dto.request.OpenThreadRequest;
import com.hallo.api.thread.mapper.model.UserOpeningThreadModel;
import com.hallo.api.thread.service.UserOpeningThreadService;
import com.hallo.fw.annotation.SafeResponse;
import com.hallo.fw.context.SecurityContext;

import lombok.RequiredArgsConstructor;

/**
 * 消息列 Tab 持久化接口（t_user_opening_thread）
 */
@RestController
@RequestMapping("/api/user-opening-thread")
@SafeResponse
@RequiredArgsConstructor
public class UserOpeningThreadController {

  private final UserOpeningThreadService userOpeningThreadService;

  /** 我的消息列 Tab 列表（按 c_id 升序） */
  @GetMapping("/list")
  public HttpResponse list() {
    return HttpResponse.success(userOpeningThreadService.list(SecurityContext.getUserId()));
  }

  /** 打开消息列（upsert 去重），返回该行 */
  @PostMapping
  public HttpResponse open(@RequestBody OpenThreadRequest request) {
    String dbChatType = UserType.fromValue(request.getChatType()).name();
    UserOpeningThreadModel model = userOpeningThreadService.open(
        SecurityContext.getUserId(), dbChatType, request.getThreadId());
    return HttpResponse.success(model);
  }

  /** 关闭单个 Tab（删行） */
  @DeleteMapping("/{chatType}/{threadId}")
  public HttpResponse close(@PathVariable String chatType, @PathVariable Long threadId) {
    String dbChatType = UserType.fromValue(chatType).name();
    userOpeningThreadService.close(SecurityContext.getUserId(), dbChatType, threadId);
    return HttpResponse.success(null);
  }

  /** 关闭全部 Tab */
  @DeleteMapping
  public HttpResponse closeAll() {
    userOpeningThreadService.closeAll(SecurityContext.getUserId());
    return HttpResponse.success(null);
  }
}
