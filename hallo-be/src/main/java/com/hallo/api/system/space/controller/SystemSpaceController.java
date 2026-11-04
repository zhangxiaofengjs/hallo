package com.hallo.api.system.space.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.system.space.dto.request.SystemSpaceCreateRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceInviteCodeRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceMemberRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceTransferRequest;
import com.hallo.api.system.space.dto.request.SystemSpaceUpdateRequest;
import com.hallo.api.system.space.dto.response.SystemSpaceMemberResponse;
import com.hallo.api.system.space.dto.response.SystemSpaceResponse;
import com.hallo.api.system.space.service.SystemSpaceService;
import com.hallo.fw.annotation.SafeResponse;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/system/space")
@SafeResponse
@RequiredArgsConstructor
public class SystemSpaceController {
  private final SystemSpaceService systemSpaceService;

  @GetMapping("/list")
  public HttpResponse getSpaces(@RequestParam(required = false, defaultValue = "") String name) {
    try {
      List<SystemSpaceResponse> spaces = systemSpaceService.getSpaceList(name);
      return HttpResponse.success(spaces);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @PostMapping("/add")
  public HttpResponse addSpace(@RequestBody SystemSpaceCreateRequest request) {
    try {
      SystemSpaceResponse space = systemSpaceService.createSpace(request);
      return HttpResponse.success(space);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @PostMapping("/update")
  public HttpResponse updateSpace(@RequestBody SystemSpaceUpdateRequest request) {
    try {
      systemSpaceService.updateSpace(request);
      return HttpResponse.success(null);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @GetMapping("/detail")
  public HttpResponse getSpaceDetail(@RequestParam String spaceUid) {
    try {
      SystemSpaceResponse space = systemSpaceService.getSpaceDetail(spaceUid);
      return HttpResponse.success(space);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  /**
   * 生成（或重新生成）空间邀请码：前后台空间设置弹窗共用。
   */
  @PostMapping("/invite-code")
  public HttpResponse generateInviteCode(@RequestBody SystemSpaceInviteCodeRequest request) {
    try {
      SystemSpaceResponse space = systemSpaceService.generateInviteCode(request);
      return HttpResponse.success(space);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @GetMapping("/members")
  public HttpResponse listMembers(@RequestParam String spaceUid) {
    try {
      List<SystemSpaceMemberResponse> members = systemSpaceService.listMembers(spaceUid);
      return HttpResponse.success(members);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @GetMapping("/candidates")
  public HttpResponse searchCandidates(@RequestParam String spaceUid,
      @RequestParam(required = false, defaultValue = "") String keyword) {
    try {
      List<SystemSpaceMemberResponse> users = systemSpaceService.searchCandidates(spaceUid, keyword);
      return HttpResponse.success(users);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @PostMapping("/member/add")
  public HttpResponse addMember(@RequestBody SystemSpaceMemberRequest request) {
    try {
      systemSpaceService.addMember(request);
      return HttpResponse.success(null);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @PostMapping("/member/role")
  public HttpResponse updateMemberRole(@RequestBody SystemSpaceMemberRequest request) {
    try {
      systemSpaceService.updateMemberRole(request);
      return HttpResponse.success(null);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @PostMapping("/member/transfer-owner")
  public HttpResponse transferOwner(@RequestBody SystemSpaceTransferRequest request) {
    try {
      systemSpaceService.transferOwner(request);
      return HttpResponse.success(null);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }

  @PostMapping("/member/remove")
  public HttpResponse removeMember(@RequestBody SystemSpaceMemberRequest request) {
    try {
      systemSpaceService.removeMember(request);
      return HttpResponse.success(null);
    } catch (Exception e) {
      return HttpResponse.error(e.getMessage());
    }
  }
}
