package com.hallo.api.group.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.group.dto.request.CreateGroupCheckinRequest;
import com.hallo.api.group.dto.response.GroupCheckinDetailResponse;
import com.hallo.api.group.dto.response.GroupCheckinResponse;
import com.hallo.api.group.service.GroupCheckinService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/group")
@SafeResponse
@RequiredArgsConstructor
public class GroupCheckinController {

  private final GroupCheckinService checkinService;

  /**
   * 发起群签到（群内任意成员）
   */
  @PostMapping("/{groupUid}/checkin")
  public HttpResponse createCheckin(@PathVariable String groupUid,
      @RequestBody CreateGroupCheckinRequest request) {
    GroupCheckinResponse response = checkinService.createCheckin(groupUid, request);
    return HttpResponse.success(response);
  }

  /**
   * 签到
   */
  @PostMapping("/{groupUid}/checkin/{checkinId}/join")
  public HttpResponse joinCheckin(@PathVariable String groupUid, @PathVariable Long checkinId) {
    checkinService.joinCheckin(groupUid, checkinId);
    return HttpResponse.success(null);
  }

  /**
   * 结束签到（仅发起人）
   */
  @PostMapping("/{groupUid}/checkin/{checkinId}/close")
  public HttpResponse closeCheckin(@PathVariable String groupUid, @PathVariable Long checkinId) {
    checkinService.closeCheckin(groupUid, checkinId);
    return HttpResponse.success(null);
  }

  /**
   * 手动催办未签到成员（仅发起人）
   */
  @PostMapping("/{groupUid}/checkin/{checkinId}/remind")
  public HttpResponse remindCheckin(@PathVariable String groupUid, @PathVariable Long checkinId) {
    checkinService.remindCheckin(groupUid, checkinId);
    return HttpResponse.success(null);
  }

  /**
   * 查询单个签到详情（已签/未签名单）
   */
  @GetMapping("/{groupUid}/checkin/{checkinId}")
  public HttpResponse getCheckinDetail(@PathVariable String groupUid, @PathVariable Long checkinId) {
    GroupCheckinDetailResponse response = checkinService.getCheckinDetail(groupUid, checkinId);
    return HttpResponse.success(response);
  }

  /**
   * 查当前群所有进行中签到（横幅/进行中列表）
   */
  @GetMapping("/{groupUid}/checkin/active")
  public HttpResponse getActiveCheckins(@PathVariable String groupUid) {
    List<GroupCheckinResponse> response = checkinService.getActiveCheckins(groupUid);
    return HttpResponse.success(response);
  }

  /**
   * 查历史签到列表（分页）
   */
  @GetMapping("/{groupUid}/checkin")
  public HttpResponse getCheckinHistory(@PathVariable String groupUid,
      @RequestParam(defaultValue = "1") int page,
      @RequestParam(defaultValue = "10") int size) {
    List<GroupCheckinResponse> response = checkinService.getCheckinHistory(groupUid, page, size);
    return HttpResponse.success(response);
  }
}
