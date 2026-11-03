package com.hallo.api.system.user.controller;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.request.UserRequest;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.system.user.dto.request.UpdateUseRequest;
import com.hallo.api.system.user.dto.response.SystemUserResponse;
import com.hallo.api.system.user.service.SystemUserService;
import com.hallo.fw.annotation.SafeResponse;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/system/user")
@SafeResponse
@RequiredArgsConstructor
public class SystemUserController {
  private final SystemUserService systemUserService;
  
  /**
   * 查询获取用户信息
   * 
   * @param nickname
   * @return
   */
  @GetMapping("/list")
  public HttpResponse getUsers(@RequestParam(required = false, defaultValue = "") String nickname) {
    List<SystemUserResponse> users = systemUserService.getUserList(nickname);
    return HttpResponse.success(users);
  }

  /**
   * 新增用户
   *
   * @param request
   * @return
   */
  @PostMapping("/add")
  public HttpResponse addUser(@RequestBody UpdateUseRequest request) {
    String password = systemUserService.addUser(request);
    return HttpResponse.success(password);
  }

    /**
     * 更新用户信息
     *
     * @param request
     * @return
     */
    @PostMapping("/update")
    public HttpResponse updateUser(@RequestBody UpdateUseRequest request) {
      try {
        systemUserService.updateUser(request);
        return HttpResponse.success(null);
      } catch (Exception e) {
        return HttpResponse.error(e.getMessage());
      }
    }

    /**
     * 删除用户
     *
     * @param UserRequest
     * @return
     */
    @PostMapping("/delete")
    public HttpResponse deleteUser(@RequestBody UserRequest request) {
      try {
        systemUserService.deleteUser(request);
        return HttpResponse.success(null);
      } catch (Exception e) {
        return HttpResponse.error(e.getMessage());
      }
    }

    /**
     * 恢复已注销用户
     *
     * @param request
     * @return
     */
    @PostMapping("/restore")
    public HttpResponse restoreUser(@RequestBody UserRequest request) {
      try {
        systemUserService.restoreUser(request);
        return HttpResponse.success(null);
      } catch (Exception e) {
        return HttpResponse.error(e.getMessage());
      }
    }

    /**
     * 重置用户密码（生成随机 6 位密码）
     *
     * @param request
     * @return
     */
    @PostMapping("/reset-password")
    public HttpResponse resetPassword(@RequestBody UserRequest request) {
      try {
        String newPassword = systemUserService.resetPassword(request.getUid());
        return HttpResponse.success(newPassword);
      } catch (Exception e) {
        return HttpResponse.error(e.getMessage());
      }
    }
}
