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
import com.hallo.api.group.dto.request.AddUsersToGroupRequest;
import com.hallo.api.group.dto.request.CreateGroupRequest;
import com.hallo.api.group.dto.request.SetGroupAdminsRequest;
import com.hallo.api.group.dto.request.TransferOwnerRequest;
import com.hallo.api.group.dto.request.UpdateGroupRequest;
import com.hallo.api.group.dto.response.GroupUserResponse;
import com.hallo.api.group.service.GroupService;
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
   * 更新群组信息
   */
  @PutMapping("/{groupUid}")
  public HttpResponse updateGroup(@PathVariable String groupUid, @RequestBody UpdateGroupRequest request) {
    groupService.updateGroup(groupUid, request);
    return HttpResponse.success(null);
  }

  /**
   * 设置群管理员
   */
  @PutMapping("/{groupUid}/admins")
  public HttpResponse setGroupAdmins(@PathVariable String groupUid, @RequestBody SetGroupAdminsRequest request) {
    groupService.setGroupAdmins(groupUid, request);
    return HttpResponse.success(null);
  }

  /**
   * 转让群主
   */
  @PostMapping("/{groupUid}/transfer-owner")
  public HttpResponse transferOwner(@PathVariable String groupUid, @RequestBody TransferOwnerRequest request) {
    groupService.transferOwner(groupUid, request);
    return HttpResponse.success(null);
  }
}
