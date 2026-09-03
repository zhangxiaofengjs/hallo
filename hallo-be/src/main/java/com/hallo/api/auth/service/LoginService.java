package com.hallo.api.auth.service;

import java.util.List;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.hallo.api.auth.dto.request.UserLoginRequest;
import com.hallo.api.auth.dto.response.UserLogin;
import com.hallo.api.user.mapper.model.UserModel;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.exception.BizException;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
import com.hallo.api.shared.repository.UserRepository;

import io.jsonwebtoken.Claims;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LoginService {
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtUtil jwtUtil;

  /**
   * 用户登录
   * 
   * @param request
   * @return
   */
  public UserLogin login(UserLoginRequest request) {
    if (request.getUserToken() != null) {
      try {
        Claims claims = jwtUtil.parseToken(request.getUserToken());

        String uid = claims.getSubject();
        if (uid == null) {
          return BizException.throwException("登录信息已过期，请重新登录");
        }
        UserRepositoryModel user = userRepository.getUserByUid(uid);
        if (user == null) {
          return BizException.throwException("登录信息已过期，请重新登录");
        }

        if (user.getStatus() == UserStatus.CANCELED) {
          return BizException.throwException("该账号已注销，无法登录");
        }
        UserModel dto = new UserModel();
        BeanUtils.copyProperties(user, dto);
        String token = jwtUtil.createToken(uid);
        return new UserLogin().setToken(token).setUser(User.from(dto));
      } catch (Exception e) {
        return BizException.throwException("登录信息已过期，请重新登录");
      }
    } else if (request.getAccount() != null && request.getPassword() != null) {
      UserRepositoryParam parameter = new UserRepositoryParam();
      parameter.setAccount(request.getAccount());
      List<UserRepositoryModel> userList = userRepository.getUserList(parameter);
      if (userList.size() == 0) {
        return BizException.throwException("账号或密码不正确");
      }
      UserRepositoryModel user = userList.get(0);
      UserModel dto = new UserModel();
      BeanUtils.copyProperties(user, dto);
      if (dto.getStatus() == UserStatus.CANCELED) {
        return BizException.throwException("该账号已注销，无法登录");
      }

      if (!passwordEncoder.matches(request.getPassword(), dto.getPassword())) {
        return BizException.throwException("账号或密码不正确");
      }

      // 发行新的token
      String token = jwtUtil.createToken(user.getUid());

      return new UserLogin().setToken(token).setUser(User.from(dto));
    } else {
      return BizException.throwException("登录信息已过期，请重新登录");
    }
  }
}