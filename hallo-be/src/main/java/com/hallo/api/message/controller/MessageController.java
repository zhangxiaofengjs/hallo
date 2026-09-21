package com.hallo.api.message.controller;

import java.util.List;

import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.Message;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.message.dto.request.MessageByIdRequest;
import com.hallo.api.message.dto.request.MessageContextRequest;
import com.hallo.api.message.dto.request.MessageReactionRequest;
import com.hallo.api.message.dto.request.MessageRequest;
import com.hallo.api.message.dto.request.MessageSearchRequest;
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

  /**
   * 加载消息列回复（rootId 必填）
   */
  @RequestMapping("thread-replies")
  public HttpResponse threadReplies(@RequestBody MessageRequest request) {
    List<Message> messages = messageService.getLoginUserMessages(request);
    return HttpResponse.success(messages);
  }

  /**
   * 按 id 取单条消息（消息列根消息懒校验）
   */
  @RequestMapping("message-by-id")
  public HttpResponse messageById(@RequestBody MessageByIdRequest request) {
    Message message = messageService.getMessageById(request.getId(), request.getType());
    return HttpResponse.success(message);
  }

  /**
   * 给消息添加表情反应
   */
  @RequestMapping("add-reaction")
  public HttpResponse addReaction(@RequestBody MessageReactionRequest request) {
    Message message = messageService.addReaction(request.getMessageId(), request.getType(),
        request.getReaction());
    return HttpResponse.success(message);
  }

  /**
   * 移除登录用户对消息的表情反应
   */
  @RequestMapping("remove-reaction")
  public HttpResponse removeReaction(@RequestBody MessageReactionRequest request) {
    Message message = messageService.removeReaction(request.getMessageId(), request.getType(),
        request.getReaction());
    return HttpResponse.success(message);
  }

  /**
   * 跨会话关键词搜索消息（包含消息列回复，可指定发送者过滤）
   */
  @RequestMapping("search")
  public HttpResponse search(@RequestBody MessageSearchRequest request) {
    List<Message> messages = messageService.searchMessages(request);
    return HttpResponse.success(messages);
  }

  /**
   * 取以某消息 id 为中心的一段消息窗口（跳转定位）
   */
  @RequestMapping("context")
  public HttpResponse context(@RequestBody MessageContextRequest request) {
    List<Message> messages = messageService.getMessageContext(request);
    return HttpResponse.success(messages);
  }
}
