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
import com.hallo.api.group.service.GroupService;
import com.hallo.api.group.dto.request.CreateGroupRequest;
import com.hallo.api.group.dto.request.AddUsersToGroupRequest;
import com.hallo.api.group.dto.request.CreateGroupAnnouncementRequest;
import com.hallo.api.group.dto.request.UpdateGroupAnnouncementRequest;
import com.hallo.api.group.dto.response.GroupAnnouncementReadStatusResponse;
import com.hallo.api.group.dto.response.GroupAnnouncementResponse;
import com.hallo.api.group.dto.response.GroupUserResponse;
import com.hallo.fw.annotation.SafeResponse;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/group")
@SafeResponse
@RequiredArgsConstructor
public class GroupController {
    private final GroupService groupService;

    /**
     * 添加群组
     */
    @PostMapping
    public HttpResponse addGroup(@RequestBody CreateGroupRequest request) {
        groupService.addGroup(request);
        return HttpResponse.success(null);
    }

    /**
     * 添加用户到群组
     */
    @PostMapping("/{groupUid}/users")
    public HttpResponse addUsersToGroup(@PathVariable String groupUid, @RequestBody AddUsersToGroupRequest request) {
        groupService.addUsersToGroup(groupUid, request);
        return HttpResponse.success(null);
    }

    /**
     * 查询群组成员
     */
    @GetMapping("/{groupUid}/users")
    public HttpResponse getUsersFromGroup(@PathVariable String groupUid) {
        List<GroupUserResponse> users = groupService.getUsersFromGroup(groupUid);
        return HttpResponse.success(users);
    }

    /**
     * 从群组移除成员
     */
    @DeleteMapping("/{groupUid}/users/{userUid}")
    public HttpResponse removeUserFromGroup(@PathVariable String groupUid, @PathVariable String userUid) {
        boolean groupDeleted = groupService.removeUserFromGroup(groupUid, userUid);
        return HttpResponse.success(groupDeleted);
    }

    /**
     * 查询群公告列表
     */
    @GetMapping("/{groupUid}/announcements")
    public HttpResponse getAnnouncements(@PathVariable String groupUid) {
        List<GroupAnnouncementResponse> list = groupService.getAnnouncements(groupUid);
        return HttpResponse.success(list);
    }

    /**
     * 查询群组未读公告
     */
    @GetMapping("/{groupUid}/announcements/unread")
    public HttpResponse getUnreadAnnouncements(@PathVariable String groupUid) {
        List<GroupAnnouncementResponse> list = groupService.getUnreadAnnouncements(groupUid);
        return HttpResponse.success(list);
    }

    /**
     * 创建群公告
     */
    @PostMapping("/{groupUid}/announcements")
    public HttpResponse createAnnouncement(@PathVariable String groupUid, @RequestBody CreateGroupAnnouncementRequest request) {
        GroupAnnouncementResponse result = groupService.createAnnouncement(groupUid, request);
        return HttpResponse.success(result);
    }

    /**
     * 更新群公告
     */
    @PutMapping("/{groupUid}/announcements/{announcementId}")
    public HttpResponse updateAnnouncement(@PathVariable String groupUid, @PathVariable Integer announcementId, @RequestBody UpdateGroupAnnouncementRequest request) {
        groupService.updateAnnouncement(groupUid, announcementId, request);
        return HttpResponse.success(null);
    }

    /**
     * 删除群公告
     */
    @DeleteMapping("/{groupUid}/announcements/{announcementId}")
    public HttpResponse deleteAnnouncement(@PathVariable String groupUid, @PathVariable Integer announcementId) {
        groupService.deleteAnnouncement(groupUid, announcementId);
        return HttpResponse.success(null);
    }

    /**
     * 标记群公告为已读
     */
    @PostMapping("/{groupUid}/announcements/{announcementId}/read")
    public HttpResponse markAsRead(@PathVariable String groupUid, @PathVariable Integer announcementId) {
        groupService.markAsRead(groupUid, announcementId);
        return HttpResponse.success(null);
    }

    /**
     * 标记全部群公告为已读
     */
    @PostMapping("/{groupUid}/announcements/read")
    public HttpResponse markAllAsRead(@PathVariable String groupUid) {
        groupService.markAllAsRead(groupUid);
        return HttpResponse.success(null);
    }

    /**
     * 切换群公告置顶状态
     */
    @PostMapping("/{groupUid}/announcements/{announcementId}/pin")
    public HttpResponse togglePin(@PathVariable String groupUid, @PathVariable Integer announcementId) {
        groupService.togglePin(groupUid, announcementId);
        return HttpResponse.success(null);
    }

    /**
     * 查询群公告已读状态
     */
    @GetMapping("/{groupUid}/announcements/{announcementId}/read-status")
    public HttpResponse getReadStatus(@PathVariable String groupUid, @PathVariable Integer announcementId) {
        GroupAnnouncementReadStatusResponse result = groupService.getReadStatus(groupUid, announcementId);
        return HttpResponse.success(result);
    }
}
