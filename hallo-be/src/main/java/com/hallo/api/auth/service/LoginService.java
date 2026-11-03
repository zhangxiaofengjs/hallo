package com.hallo.api.auth.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;

import com.hallo.api.auth.dto.request.SwitchSpaceRequest;
import com.hallo.api.auth.dto.request.UserLoginRequest;
import com.hallo.api.auth.dto.response.LoginSpace;
import com.hallo.api.auth.dto.response.UserLogin;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.GroupMessageRepository;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserMessageRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.config.PasswordEncoder;
import com.hallo.fw.config.interceptor.JwtHandshakeInterceptor;
import com.hallo.fw.config.websocket.UserPresenceTracker;
import com.hallo.fw.config.websocket.UserSessionRegistry;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.context.UserCache;
import com.hallo.fw.exception.BizException;

import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LoginService {
  private final UserRepository userRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtUtil jwtUtil;
  private final UserCache userCache;
  private final SpaceRepository spaceRepository;
  private final UserSpaceRepository userSpaceRepository;
  private final UserSessionRegistry sessionRegistry;
  private final UserPresenceTracker presenceTracker;
  private final UserMessageRepository userMessageRepository;
  private final GroupMessageRepository groupMessageRepository;
  private final UserGroupRepository userGroupRepository;

  /**
   * 用户登录
   *
   * @param request
   * @return
   */
  public UserLogin login(UserLoginRequest request, HttpServletRequest httpRequest,
      HttpServletResponse response) {
    UserLogin res = doLogin(request);

    // 登录态 cookie 与 Authorization 头携带同一个 JWT：/file/** 下载靠 cookie 鉴权
    // （浏览器给 <img> 发不出自定义头），API 仍走 header
    response.addHeader(HttpHeaders.SET_COOKIE,
        jwtUtil.tokenCookie(res.getToken(), httpRequest.isSecure()).toString());
    return res;
  }

  /**
   * 切换当前空间：校验成员资格，并把发起切换的 WS 会话翻到新空间（只动 attributes 与台账，
   * 不重建连接）。不重签 token，也不回 user。连接已死时跳过翻转，重连握手会落到新空间。
   * 返回该用户最新的空间列表，前端直接用它刷新，不再二次请求。
   */
  public List<LoginSpace> switchSpace(SwitchSpaceRequest request) {
    String userUid = SecurityContext.getUserUid();
    User user = userCache.getUser(userUid);
    if (user == null || user.getId() == null) {
      BizException.throwException("用户不存在");
    }
    Long spaceId = spaceRepository.requireSpaceId(request.getSpaceUid());
    if (!userSpaceRepository.hasMember(user.getId(), spaceId)) {
      BizException.throwException("无权切换到该空间");
    }
    SpaceRepositoryModel targetSpace = spaceRepository.getSpace(request.getSpaceUid());
    if (targetSpace != null && Boolean.TRUE.equals(targetSpace.getLocked())) {
      BizException.throwException("空间已锁定，请联系管理员");
    }
    String clientSessionId = request.getWsSessionId();
    if (clientSessionId != null && !clientSessionId.isEmpty()) {
      UserSessionRegistry.ClientSession session = sessionRegistry.sessionOfClient(clientSessionId);
      Map<String, Object> sessionAttributes = session == null ? null : session.attributes();
      if (sessionAttributes != null) {
        SpaceScope scope = new SpaceScope(spaceId, request.getSpaceUid());

        // attributes 是该 WS 会话的活引用：翻它是为了该连接后续的 STOMP 消息——
        // StompAuthChannelInterceptor 按它设 SpaceContext（@MessageMapping 走新空间），
        // WsExceptionHandler 按它回放空间；台账侧由下面的 sessionMoved 同步，两边一致才不串空间
        sessionAttributes.put(JwtHandshakeInterceptor.SESSION_KEY_SPACE_SCOPE, scope);
        presenceTracker.sessionMoved(userUid, session.sessionId(), scope);
      }
    }
    return listLoginSpaces(user.getId());
  }

  /**
   * 该用户加入的全部空间（auth 响应形态）：登录与切空间共用。
   * 只用 shared 层的仓储拼装，不依赖 space 层的 service/dto。
   */
  private List<LoginSpace> listLoginSpaces(Long userId) {
    List<UserSpaceRepositoryModel> memberships = userSpaceRepository
        .getList(new UserSpaceRepositoryParam().setUserId(userId));
    List<LoginSpace> spaces = new ArrayList<>(memberships.size());
    for (UserSpaceRepositoryModel membership : memberships) {
      SpaceRepositoryModel space = spaceRepository.getSpace(membership.getSpaceId());
      if (space == null) {
        continue;
      }
      spaces.add(new LoginSpace()
          .setSpaceId(space.getId())
          .setSpaceUid(space.getUid())
          .setName(space.getName())
          .setAvatar(space.getAvatar())
          .setDescription(space.getDescription())
          .setRole(membership.getRole())
          .setUnread(unreadOf(userId, space.getId(), space.getUid())));
    }
    return spaces;
  }

  /**
   * 该空间的未读快照（口径与会话列表一致：单聊 + 群聊主会话）。
   * 逐空间切上下文求和；失败置 0，不阻塞登录/切空间返回。
   */
  private int unreadOf(Long userId, Long spaceId, String spaceUid) {
    try {
      SpaceScope scope = new SpaceScope(spaceId, spaceUid);
      return SpaceContext.runWith(scope, () -> {
        long total = userMessageRepository.countUnread(userId);
        UserGroupRepositoryParam param = new UserGroupRepositoryParam().setUserId(userId);
        for (UserGroupRepositoryModel membership : userGroupRepository.getUserGroupList(param)) {
          Long groupId = membership.getGroupId();
          Long lastRead = groupMessageRepository.getLastReadMessageId(groupId, userId);
          total += groupMessageRepository.countUnreadAfter(groupId, lastRead);
        }
        return total > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) total;
      });
    } catch (Exception e) {
      return 0;
    }
  }

  private UserLogin doLogin(UserLoginRequest request) {
    UserRepositoryModel user;
    String token;
    if (request.getUserToken() != null) {
      try {
        Claims claims = jwtUtil.parseToken(request.getUserToken());

        String uid = claims.getSubject();
        if (uid == null) {
          return BizException.throwException("登录信息已过期，请重新登录");
        }
        user = userRepository.getUserByUid(uid);
        if (user == null) {
          return BizException.throwException("登录信息已过期，请重新登录");
        }

        if (user.getStatus() == UserStatus.CANCELED) {
          return BizException.throwException("该账号已注销，无法登录");
        }
        token = jwtUtil.createToken(uid);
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
      user = userList.get(0);
      if (user.getStatus() == UserStatus.CANCELED) {
        return BizException.throwException("该账号已注销，无法登录");
      }

      if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
        return BizException.throwException("账号或密码不正确");
      }

      // 发行新的token
      token = jwtUtil.createToken(user.getUid());
    } else {
      return BizException.throwException("登录信息已过期，请重新登录");
    }

    // 空间随登录一次返回，前端不再二次请求：零空间直接登录失败，
    // 请求带的 spaceUid 仍是成员则沿用（甄别），否则回落到列表第一个
    List<LoginSpace> spaces = listLoginSpaces(user.getId());
    if (spaces.isEmpty()) {
      BizException.throwException("尚未加入到任何组织，请联系管理员处理");
    }

    // 如果传递的space有效则取之，否则取第一个
    String requestedSpaceUid = request.getSpaceUid();
    String activeSpaceUid = requestedSpaceUid != null
        && spaces.stream().anyMatch(s -> s.getSpaceUid().equals(requestedSpaceUid))
            ? requestedSpaceUid
            : spaces.get(0).getSpaceUid();
    return new UserLogin().setToken(token).setUser(User.from(user)).setSpaces(spaces)
        .setActiveSpaceUid(activeSpaceUid);
  }
}