package com.hallo.api.auth.service;

import org.springframework.stereotype.Service;

import com.hallo.api.auth.dto.request.RegisterRequest;
import com.hallo.api.common.enums.SystemConfigKey;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.shared.mapper.model.SystemConfigRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.SystemConfigRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWString;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class RegisterService {
  private final UserRepository userRepository;
  private final SystemConfigRepository systemConfigRepository;
  private final PasswordEncoder passwordEncoder;

  /**
   * 用户自注册
   * 
   * @param request
   */
  public void register(RegisterRequest request) {
    if (!isRegisterAllowed()) {
      BizException.throwException("注册权限已关闭");
    }
    if (request.getAccount() == null || request.getAccount().trim().isEmpty()) {
      BizException.throwException("账号不能为空");
    }
    if (request.getAccount().trim().length() > 50) {
      BizException.throwException("账号最多50个字符");
    }
    if (request.getNickname() == null || request.getNickname().trim().isEmpty()) {
      BizException.throwException("昵称不能为空");
    }
    if (request.getNickname().trim().length() > 50) {
      BizException.throwException("昵称最多50个字符");
    }
    if (request.getPassword() == null || request.getPassword().trim().isEmpty()) {
      BizException.throwException("密码不能为空");
    }
    if (request.getMail() != null && !request.getMail().trim().isEmpty()) {
      if (!FWString.isEmail(request.getMail())) {
        BizException.throwException("邮箱格式不正确");
      }
    }

    UserRepositoryModel user = userRepository.getUserByAccount(request.getAccount());
    if (user != null) {
      BizException.throwException("账号已存在");
    }

    UserRepositoryModel newUser = new UserRepositoryModel();
    newUser.setAccount(request.getAccount().trim());
    newUser.setNickname(request.getNickname().trim());
    newUser.setPassword(passwordEncoder.encode(request.getPassword()));
    if (request.getMail() != null && !request.getMail().trim().isEmpty()) {
      newUser.setMail(request.getMail().trim());
    }
    newUser.setStatus(UserStatus.OFFLINE);
    newUser.setRole(UserRoleType.USER);
    newUser.setCreatedUserId(0L);
    newUser.setUpdatedUserId(0L);

    userRepository.add(newUser);
  }

  /**
   * 检查是否允许用户自注册
   * 
   * @return
   */
  public boolean isRegisterAllowed() {
    SystemConfigRepositoryModel config = systemConfigRepository.getByKey(SystemConfigKey.REGISTER_ALLOW.getKey());
    return config != null && "true".equalsIgnoreCase(config.getValue());
  }
}
