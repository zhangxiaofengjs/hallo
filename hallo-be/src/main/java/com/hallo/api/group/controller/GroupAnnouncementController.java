package com.hallo.api.group.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.group.dto.request.CreateGroupAnnouncementRequest;
import com.hallo.api.group.dto.request.UpdateGroupAnnouncementRequest;
import com.hallo.api.group.dto.response.GroupAnnouncementReadStatusResponse;
import com.hallo.api.group.dto.response.GroupAnnouncementResponse;
import com.hallo.api.group.service.GroupAnnouncementService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/group")
@SafeResponse
@RequiredArgsConstructor
public class GroupAnnouncementController {
  private final GroupAnnouncementService announcementService;

  /**
   * 查询群公告列表
   */
  @GetMapping("/{groupUid}/announcements")
  public HttpResponse getAnnouncements(@PathVariable String groupUid) {
    List<GroupAnnouncementResponse> list = announcementService.getAnnouncements(groupUid);
    return HttpResponse.success(list);
  }

  /**
   * 查询群组未读公告
   */
  @GetMapping("/{groupUid}/announcements/unread")
  public HttpResponse getUnreadAnnouncements(@PathVariable String groupUid) {
    List<GroupAnnouncementResponse> list = announcementService.getUnreadAnnouncements(groupUid);
    return HttpResponse.success(list);
  }

  /**
   * 创建群公告
   */
  @PostMapping("/{groupUid}/announcements")
  public HttpResponse createAnnouncement(@PathVariable String groupUid,
      @RequestBody CreateGroupAnnouncementRequest request) {
    GroupAnnouncementResponse result = announcementService.createAnnouncement(groupUid, request);
    return HttpResponse.success(result);
  }

  /**
   * 更新群公告
   */
  @PutMapping("/{groupUid}/announcements/{announcementId}")
  public HttpResponse updateAnnouncement(@PathVariable String groupUid, @PathVariable Long announcementId,
      @RequestBody UpdateGroupAnnouncementRequest request) {
    announcementService.updateAnnouncement(groupUid, announcementId, request);
    return HttpResponse.success(null);
  }

  /**
   * 删除群公告
   */
  @DeleteMapping("/{groupUid}/announcements/{announcementId}")
  public HttpResponse deleteAnnouncement(@PathVariable String groupUid, @PathVariable Long announcementId) {
    announcementService.deleteAnnouncement(groupUid, announcementId);
    return HttpResponse.success(null);
  }

  /**
   * 标记群公告为已读
   */
  @PostMapping("/{groupUid}/announcements/{announcementId}/read")
  public HttpResponse markAsRead(@PathVariable String groupUid, @PathVariable Long announcementId) {
    announcementService.markAsRead(groupUid, announcementId);
    return HttpResponse.success(null);
  }

  /**
   * 标记全部群公告为已读
   */
  @PostMapping("/{groupUid}/announcements/read")
  public HttpResponse markAllAsRead(@PathVariable String groupUid) {
    announcementService.markAllAsRead(groupUid);
    return HttpResponse.success(null);
  }

  /**
   * 切换群公告置顶状态
   */
  @PostMapping("/{groupUid}/announcements/{announcementId}/pin")
  public HttpResponse togglePin(@PathVariable String groupUid, @PathVariable Long announcementId) {
    announcementService.togglePin(groupUid, announcementId);
    return HttpResponse.success(null);
  }

  /**
   * 查询群公告已读状态
   */
  @GetMapping("/{groupUid}/announcements/{announcementId}/read-status")
  public HttpResponse getReadStatus(@PathVariable String groupUid, @PathVariable Long announcementId) {
    GroupAnnouncementReadStatusResponse result = announcementService.getReadStatus(groupUid, announcementId);
    return HttpResponse.success(result);
  }
}
