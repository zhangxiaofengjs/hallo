package com.hallo.api.space.controller;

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
import com.hallo.api.space.dto.CreateSpaceRequest;
import com.hallo.api.space.dto.RoleUpdateRequest;
import com.hallo.api.space.dto.SpaceDto;
import com.hallo.api.space.dto.SpaceMemberDto;
import com.hallo.api.space.service.SpaceService;
import com.hallo.fw.annotation.SafeResponse;
import com.hallo.fw.context.SecurityContext;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api")
@SafeResponse
@RequiredArgsConstructor
public class SpaceController {
  private final SpaceService spaceService;

  @PostMapping("space/create")
  public HttpResponse createSpace(@RequestBody CreateSpaceRequest request) {
    SpaceDto res = spaceService.createUserSpace(SecurityContext.getUserUid(), request.getName(),
        request.getDescription());
    return HttpResponse.success(res);
  }

  @GetMapping("space/members")
  public HttpResponse members() {
    List<SpaceMemberDto> res = spaceService.listMembers();
    return HttpResponse.success(res);
  }

  @PutMapping("space/member/{userId}")
  public HttpResponse updateMemberRole(@PathVariable Long userId,
      @RequestBody RoleUpdateRequest request) {
    spaceService.updateMemberRole(userId, request.getRole());
    return HttpResponse.success(null);
  }

  @DeleteMapping("space/member/{userId}")
  public HttpResponse removeMember(@PathVariable Long userId) {
    spaceService.removeMember(userId);
    return HttpResponse.success(null);
  }
}
