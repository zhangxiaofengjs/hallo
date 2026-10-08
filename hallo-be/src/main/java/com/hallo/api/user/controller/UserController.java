package com.hallo.api.user.controller;

import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.dto.request.UserRequest;
import com.hallo.api.common.dto.response.HttpResponse;
import com.hallo.api.user.dto.request.AddFriendRequest;
import com.hallo.api.user.dto.request.ChangePasswordRequest;
import com.hallo.api.user.dto.request.UpdateAccountRequest;
import com.hallo.api.user.dto.request.UpdateAvatarRequest;
import com.hallo.api.user.dto.request.UpdateNicknameRequest;
import com.hallo.api.user.dto.request.UpdateSignatureRequest;
import com.hallo.api.user.models.UserGroup;
import com.hallo.api.user.service.UserService;
import com.hallo.fw.annotation.SafeResponse;
import lombok.RequiredArgsConstructor;

/**
 * 
 * @author zhangxiaofeng
 * @create 2025年9月28日 16:10:04
 */
@RestController
@RequestMapping("/api/user")
@SafeResponse
@RequiredArgsConstructor
public class UserController {
  private final UserService userService;

  /**
   * 获取登录 用户的信息
   * 
   * @return
   */
  @GetMapping("login-user")
  public HttpResponse loginUser() {
    User user = userService.getLoginUser();
    return HttpResponse.success(user);
  }

  /**
   * 获取登录用户的群组和联系人
   * 
   * @return
   */
  @GetMapping("login-user-groups")
  public HttpResponse loginUserGroups() {
    List<UserGroup> userGroups = userService.getLoginUserGroups();
    return HttpResponse.success(userGroups);
  }

  /**
   * 获取所有用户（排除自身和已注销），支持关键词搜索
   *
   * @param keyword 搜索关键词（昵称/邮箱）
   * @return
   */
  @GetMapping("/all")
  public HttpResponse allUsers(@RequestParam(defaultValue = "") String keyword) {
    List<User> users = userService.getAllUsers(keyword);
    return HttpResponse.success(users);
  }

  /**
   * 批量添加好友
   *
   * @param request
   * @return
   */
  @PostMapping("/friend/add")
  public HttpResponse addFriends(@RequestBody AddFriendRequest request) {
    userService.addFriends(request.getUserUids());
    return HttpResponse.success(null);
  }

  /**
   * 删除好友（双向删除）
   */
  @DeleteMapping("/friend/remove/{userUid}")
  public HttpResponse removeFriend(@PathVariable String userUid) {
    userService.removeFriend(userUid);
    return HttpResponse.success(null);
  }

  /**
   * 获取用户或组信息
   *
   * @param request
   * @return
   */
  @RequestMapping("/user")
  public HttpResponse user(@RequestBody UserRequest request) {
    User user = userService.getUser(request);
    return HttpResponse.success(user);
  }

  /**
   * 设置当前用户头像：内置头像传 {@code avatar} 字段，自定义头像传 {@code file} 字段，
   * 统一 multipart 表单，一次记住一个接口。
   */
  @PostMapping("/avatar")
  public HttpResponse updateAvatar(UpdateAvatarRequest request) {
    User user = userService.updateAvatar(request);
    return HttpResponse.success(user);
  }

  /**
   * 更新个性状态
   */
  @PostMapping("/signature")
  public HttpResponse updateSignature(@RequestBody UpdateSignatureRequest request) {
    User user = userService.updatePersonalSignature(request.getPersonalSignature(), request.getPersonalStatus());
    return HttpResponse.success(user);
  }

  /**
   * 更新当前用户昵称
   */
  @PostMapping("/nickname")
  public HttpResponse updateNickname(@RequestBody UpdateNicknameRequest request) {
    User user = userService.updateNickname(request.getNickname());
    return HttpResponse.success(user);
  }

  /**
   * 更新当前用户账号
   */
  @PostMapping("/account")
  public HttpResponse updateAccount(@RequestBody UpdateAccountRequest request) {
    User user = userService.updateAccount(request.getAccount());
    return HttpResponse.success(user);
  }

  /**
   * 修改当前用户密码
   */
  @PostMapping("/password")
  public HttpResponse changePassword(@RequestBody ChangePasswordRequest request) {
    userService.changePassword(request.getOldPassword(), request.getNewPassword());
    return HttpResponse.success(null);
  }

}
