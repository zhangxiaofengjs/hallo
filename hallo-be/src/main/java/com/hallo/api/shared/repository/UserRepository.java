package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.shared.mapper.UserRepositoryMapper;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserRepository {
  private final UserRepositoryMapper userRepositoryMapper;

  /**
   * 查询用户列表
   *
   * @param param
   * @return
   */
  public List<UserRepositoryModel> getUserList(UserRepositoryParam param) {
    if (param == null) {
      param = new UserRepositoryParam();
    }
    List<UserRepositoryModel> userList = userRepositoryMapper.getUserList(param);
    return userList;
  }

  /**
   * 根据UID查询用户信息
   *
   * @param uid
   * @return
   */
  public UserRepositoryModel getUserByUid(String uid) {
    UserRepositoryParam parameter = new UserRepositoryParam();
    parameter.setUid(uid);
    List<UserRepositoryModel> users = getUserList(parameter);
    if (users.size() == 1) {
      return users.get(0);
    }
    return null;
  }

  /**
   * 根据ID查询用户信息
   *
   * @param uid
   * @return
   */
  public UserRepositoryModel getUserById(Long id) {
    if (id == null) {
      return null;
    }
    UserRepositoryParam parameter = new UserRepositoryParam();
    parameter.setId(id);
    List<UserRepositoryModel> users = getUserList(parameter);
    if (users.size() == 1) {
      return users.get(0);
    }
    return null;
  }

  /**
   * 根据账号查询用户信息
   *
   * @param account
   * @return
   */
  public UserRepositoryModel getUserByAccount(String account) {
    if (account == null || account.isBlank()) {
      return null;
    }
    UserRepositoryParam parameter = new UserRepositoryParam();
    parameter.setAccount(account);
    List<UserRepositoryModel> users = getUserList(parameter);
    if (users.size() == 1) {
      return users.get(0);
    }
    return null;
  }

  /**
   * 根据邮箱查询用户信息
   *
   * @param mail
   * @return
   */
  public UserRepositoryModel getUserByMail(String mail) {
    if (mail == null || mail.isBlank()) {
      return null;
    }
    UserRepositoryParam parameter = new UserRepositoryParam();
    parameter.setMail(mail);
    List<UserRepositoryModel> users = getUserList(parameter);
    if (users.size() == 1) {
      return users.get(0);
    }
    return null;
  }

  /**
   * 根据ID列表批量查询用户
   *
   * @param ids
   * @return
   */
  public List<UserRepositoryModel> getUserListByIds(List<Long> ids) {
    if (FWList.isEmpty(ids)) {
      return FWList.create();
    }
    UserRepositoryParam param = new UserRepositoryParam();
    param.setIds(ids);
    return getUserList(param);
  }

  /**
   * 添加用户记录
   *
   * @param user
   */
  public void add(UserRepositoryModel user) {
    userRepositoryMapper.add(user);
  }

  /**
   * 更新用户信息
   *
   * @param 用户对象
   */
  public void update(UserRepositoryModel user) {
    userRepositoryMapper.update(user);
  }

  /**
   * 更新用户信息
   *
   * @param 用户对象
   */
  public void updateStatusById(Long id, UserStatus status) {
    UserRepositoryModel user = new UserRepositoryModel();
    user.setId(id);
    user.setStatus(status);
    user.setUpdatedUserId(SecurityContext.getUserId());
    update(user);
  }

  /**
   * 按用户 ID 更新头像
   *
   * @param id
   * @param avatar
   */
  public void updateAvatarById(Long id, String avatar) {
    UserRepositoryModel user = new UserRepositoryModel();
    user.setId(id);
    user.setAvatar(avatar);
    user.setUpdatedUserId(SecurityContext.getUserId());
    update(user);
  }

  /**
   * 查询用户的所有好友 UID 列表
   *
   * @param userId
   * @return
   */
  public List<String> getFriendUids(Long userId) {
    return userRepositoryMapper.getFriendUids(userId);
  }

}