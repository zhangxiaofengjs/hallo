package com.hallo.api.thread.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.common.enums.UserType;
import com.hallo.api.thread.dto.request.ThreadReadRequest;
import com.hallo.api.thread.dto.response.FollowStatusResponse;
import com.hallo.api.thread.mapper.model.FollowUnreadModel;
import com.hallo.api.thread.service.ThreadFollowService;
import com.hallo.fw.annotation.SafeResponse;
import com.hallo.fw.context.SecurityContext;

import lombok.RequiredArgsConstructor;

/**
 * 消息列关注与已读接口
 *
 * 路径中的 chatType 为小写 user/group（前端值），落库转 UserType 枚举名（大写）
 */
@RestController
@RequestMapping("/api/thread")
@SafeResponse
@RequiredArgsConstructor
public class ThreadController {

  private final ThreadFollowService threadFollowService;

  /** 关注且有未读的消息列列表（「新回复」悬停列表的未打开条目；已打开 Tab 的去重由前端处理） */
  @GetMapping("/follow/unread")
  public HttpResponse unreadFollowedThreads() {
    List<FollowUnreadModel> rows = threadFollowService
        .getUnreadFollowedThreads(SecurityContext.getUserId());
    return HttpResponse.success(rows);
  }

  /** 查询关注状态 */
  @GetMapping("/{chatType}/{rootId}/follow")
  public HttpResponse followStatus(@PathVariable String chatType, @PathVariable Long rootId) {
    String dbChatType = UserType.fromValue(chatType).name();
    boolean followed = threadFollowService.isFollowed(
        SecurityContext.getUserId(), dbChatType, rootId);
    return HttpResponse.success(new FollowStatusResponse(followed));
  }

  /** 关注消息列 */
  @PostMapping("/{chatType}/{rootId}/follow")
  public HttpResponse follow(@PathVariable String chatType, @PathVariable Long rootId) {
    String dbChatType = UserType.fromValue(chatType).name();
    threadFollowService.follow(SecurityContext.getUserId(), dbChatType, rootId);
    return HttpResponse.success(null);
  }

  /** 取消关注消息列 */
  @DeleteMapping("/{chatType}/{rootId}/follow")
  public HttpResponse unfollow(@PathVariable String chatType, @PathVariable Long rootId) {
    String dbChatType = UserType.fromValue(chatType).name();
    threadFollowService.unfollow(SecurityContext.getUserId(), dbChatType, rootId);
    return HttpResponse.success(null);
  }

  /** 推进消息列已读游标（未关注时后端 no-op） */
  @PostMapping("/{chatType}/{rootId}/read")
  public HttpResponse read(@PathVariable String chatType, @PathVariable Long rootId,
      @RequestBody ThreadReadRequest request) {
    String dbChatType = UserType.fromValue(chatType).name();
    threadFollowService.advanceReadCursor(
        SecurityContext.getUserId(), dbChatType, rootId, request.getLastReadReplyId());
    return HttpResponse.success(null);
  }
}
