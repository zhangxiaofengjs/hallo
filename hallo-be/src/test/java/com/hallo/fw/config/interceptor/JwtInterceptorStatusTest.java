package com.hallo.fw.config.interceptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.fw.config.JwtUtil;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.UserCache;

import io.jsonwebtoken.Claims;

/**
 * 钉死 JWT 拦截器的状态码语义：身份无效与空间无权一律 401，靠响应体的 code 区分。
 *
 * <p>
 * 本类改过两次方向，都是有意的，别再无声地翻回去：
 * <ol>
 * <li>非成员原本也返回 401，前端据此整体登出；后来为支撑「被移出空间时回落到其它空间」
 * 改成 403，让前端能把「空间无权」和「身份失效」分开处理。</li>
 * <li>前端不再做回落——收到 401 即登出，所以状态码重新统一为 401，前端只留一条分支。</li>
 * </ol>
 *
 * <p>
 * 但 body 的 code 仍然区分 401/403：前端靠它决定是否提示「你已被移出当前空间」。
 * 因此改状态码时必须连 {@link JwtInterceptor} 写的响应体一起改，否则提示语会失准。
 */
class JwtInterceptorStatusTest {
  private static final String PREFIX = "Bearer ";

  private UserCache userCache;
  private JwtUtil jwtUtil;
  private SpaceCache spaceCache;
  private JwtInterceptor interceptor;

  private final String uid = "U1";
  private final String spaceUid = "S1";

  @BeforeEach
  void setUp() {
    userCache = mock(UserCache.class);
    jwtUtil = mock(JwtUtil.class);
    spaceCache = mock(SpaceCache.class);
    interceptor = new JwtInterceptor(userCache, spaceCache, jwtUtil);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
    RequestContextHolder.resetRequestAttributes();
  }

  private MockHttpServletRequest request(String authorization, String spaceHeader) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    if (authorization != null) {
      request.addHeader("Authorization", authorization);
    }
    if (spaceHeader != null) {
      request.addHeader("X-Space-Uid", spaceHeader);
    }
    return request;
  }

  private void givenValidToken(User user) {
    Claims claims = mock(Claims.class);
    when(claims.getSubject()).thenReturn(uid);
    when(jwtUtil.parseToken("tok")).thenReturn(claims);
    when(userCache.getUser(uid)).thenReturn(user);
  }

  private User user() {
    return new User().setId(1L).setUid(uid).setRole(UserRoleType.USER);
  }

  private com.hallo.api.shared.mapper.model.SpaceRepositoryModel spaceModel(
      Long id, String spaceUid, Boolean locked) {
    com.hallo.api.shared.mapper.model.SpaceRepositoryModel space =
        new com.hallo.api.shared.mapper.model.SpaceRepositoryModel();
    space.setId(id);
    space.setUid(spaceUid);
    space.setLocked(locked);
    return space;
  }

  /** 取响应体里的业务 code：状态码统一后，前端只能靠它分辨失败原因 */
  private static int bodyCode(MockHttpServletResponse response) throws Exception {
    return new ObjectMapper().readTree(response.getContentAsString()).get("code").asInt();
  }

  @Test
  void missingToken_returns401() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request(null, spaceUid), response, new Object()));
    assertEquals(401, response.getStatus());
  }

  @Test
  void unparsableToken_returns401() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request(PREFIX + "tok", spaceUid), response, new Object()));
    assertEquals(401, response.getStatus());
  }

  @Test
  void unknownUser_returns401() throws Exception {
    Claims claims = mock(Claims.class);
    when(claims.getSubject()).thenReturn(uid);
    when(jwtUtil.parseToken("tok")).thenReturn(claims);
    when(userCache.getUser(uid)).thenReturn(null);
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request(PREFIX + "tok", spaceUid), response, new Object()));
    assertEquals(401, response.getStatus());
  }

  @Test
  void missingSpaceHeader_returns400() throws Exception {
    givenValidToken(user());
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request(PREFIX + "tok", null), response, new Object()));
    assertEquals(400, response.getStatus());
  }

  /**
   * 自助建空间端点已删除，无空间白名单随之取消：即使曾经的白名单路径，不带空间头也一律 400。
   */
  @Test
  void formerlyOptionalPath_nowRequiresSpaceHeader() throws Exception {
    givenValidToken(user());
    MockHttpServletRequest request = request(PREFIX + "tok", null);
    request.setContextPath("/hallo");
    request.setRequestURI("/hallo/api/space/create");
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request, response, new Object()));
    assertEquals(400, response.getStatus());
    assertNull(SpaceContext.current());
  }

  @Test
  void unknownSpace_returns400_not401() throws Exception {
    givenValidToken(user());
    when(spaceCache.requireSpace("S404")).thenThrow(new IllegalStateException("空间不存在"));
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request(PREFIX + "tok", "S404"), response, new Object()));
    assertEquals(400, response.getStatus());
  }

  @Test
  void notMember_returns401() throws Exception {
    givenValidToken(user());
    when(spaceCache.requireSpace(spaceUid)).thenReturn(spaceModel(10L, spaceUid, false));
    when(spaceCache.hasMembership(uid, spaceUid)).thenReturn(false);
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request(PREFIX + "tok", spaceUid), response, new Object()));
    assertEquals(401, response.getStatus());
    assertNull(SpaceContext.current(), "非成员不得留下空间上下文");
  }

  /**
   * 状态码统一成 401 后，前端唯一还能分辨「被移出空间」与「身份失效」的依据就是 body 的 code。
   * 这条断言是那条提示语的守卫：code 若被一并改成 401，用户会看到失准的文案。
   */
  @Test
  void notMember_bodyCodeStays403() throws Exception {
    givenValidToken(user());
    when(spaceCache.requireSpace(spaceUid)).thenReturn(spaceModel(10L, spaceUid, false));
    when(spaceCache.hasMembership(uid, spaceUid)).thenReturn(false);
    MockHttpServletResponse response = new MockHttpServletResponse();
    interceptor.preHandle(request(PREFIX + "tok", spaceUid), response, new Object());
    assertEquals(403, bodyCode(response));
  }

  @Test
  void invalidToken_bodyCodeStays401() throws Exception {
    MockHttpServletResponse response = new MockHttpServletResponse();
    interceptor.preHandle(request(null, spaceUid), response, new Object());
    assertEquals(401, bodyCode(response));
  }

  @Test
  void lockedSpace_rejectsNonAdmin() throws Exception {
    givenValidToken(user());
    when(spaceCache.requireSpace(spaceUid)).thenReturn(spaceModel(10L, spaceUid, true));
    when(spaceCache.hasMembership(uid, spaceUid)).thenReturn(true);
    MockHttpServletResponse response = new MockHttpServletResponse();
    assertFalse(interceptor.preHandle(request(PREFIX + "tok", spaceUid), response, new Object()));
    assertEquals(401, response.getStatus());
    assertEquals(403, bodyCode(response));
    assertNull(SpaceContext.current(), "被锁空间不得留下空间上下文");
  }

  @Test
  void lockedSpace_passesForAdmin() throws Exception {
    User admin = new User().setId(1L).setUid(uid).setRole(UserRoleType.ADMIN);
    givenValidToken(admin);
    when(spaceCache.requireSpace(spaceUid)).thenReturn(spaceModel(10L, spaceUid, true));
    when(spaceCache.hasMembership(uid, spaceUid)).thenReturn(true);
    MockHttpServletRequest request = request(PREFIX + "tok", spaceUid);
    MockHttpServletResponse response = new MockHttpServletResponse();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

    assertTrue(interceptor.preHandle(request, response, new Object()));

    assertNotNull(SpaceContext.current());
    assertEquals(10L, SpaceContext.requireSpaceId());
  }

  @Test
  void member_passesAndBindsSpaceContext() throws Exception {
    User user = user();
    givenValidToken(user);
    when(spaceCache.requireSpace(spaceUid)).thenReturn(spaceModel(10L, spaceUid, false));
    when(spaceCache.hasMembership(uid, spaceUid)).thenReturn(true);
    MockHttpServletRequest request = request(PREFIX + "tok", spaceUid);
    MockHttpServletResponse response = new MockHttpServletResponse();
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));

    assertTrue(interceptor.preHandle(request, response, new Object()));

    assertNotNull(SpaceContext.current());
    assertEquals(10L, SpaceContext.requireSpaceId());
    assertEquals(spaceUid, SpaceContext.current().spaceUid());
    assertEquals(user, SecurityContext.getUser());
  }
}
