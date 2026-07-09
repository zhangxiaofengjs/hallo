package com.hallo.api.group.controller;

import java.util.List;

import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.group.service.GroupService;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.group.dto.request.AddGroupRequest;
import com.hallo.api.group.dto.request.AddUsersToGroupRequest;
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
    @PostMapping("/add")
    public HttpResponse addGroup(@RequestBody AddGroupRequest request) {
        groupService.addGroup(request.getName());
        return HttpResponse.success(null);
    }

    /**
     * 添加用户到群组
     */
    @PostMapping("/add/users")
    public HttpResponse addUsersToGroup(@RequestBody AddUsersToGroupRequest request) {
        groupService.addUsersToGroup(request);
        return HttpResponse.success(null);
    }

    /**
     * 查询群组成员
     */
    @GetMapping("/{groupUid}/users")
    public HttpResponse getUsersFromGroup(@PathVariable String groupUid) {
        List<UserRepositoryModel> users = groupService.getUsersFromGroup(groupUid);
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
}
