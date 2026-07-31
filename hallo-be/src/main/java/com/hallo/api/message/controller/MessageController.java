package com.hallo.api.message.controller;

import java.util.List;

import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.message.dto.request.MessageRequest;
import com.hallo.api.message.service.MessageService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

/**
 *
 * @author zhangxiaofeng
 * @create 2025年9月28日 16:10:04
 */
@RestController
@RequestMapping("/api/message")
@SafeResponse
@RequiredArgsConstructor
public class MessageController {
  private final MessageService messageService;

  /**
   * 获取登录用户的消息
   *
   * @param request
   * @return
   */
  @RequestMapping("login-user-messages")
  public HttpResponse loginUserMessages(@RequestBody MessageRequest request) {
    List<Message> messages = messageService.getLoginUserMessages(request);
    return HttpResponse.success(messages);
  }
}
