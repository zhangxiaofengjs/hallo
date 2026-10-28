package com.hallo.api.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.components.file.LocalFileStorageService;
import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.file.service.FileUploadService;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.config.system.FileConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;

class FileUploadServiceAvatarTest {
  private FileUploadService service;
  private LocalFileStorageService storageService;
  private SpaceRepository spaceRepository;
  private GroupRepository groupRepository;
  private UserGroupRepository userGroupRepository;
  private UserRepository userRepository;

  @BeforeEach
  void setUp() {
    loginAs(UserRoleType.USER);
    SpaceContext.set(new SpaceScope(10L, "S1"));

    storageService = mock(LocalFileStorageService.class);
    when(storageService.storeAvatar(any(), any())).thenReturn("avatars/space-S1.png");
    FileConfig fileConfig = mock(FileConfig.class);
    when(fileConfig.getUrlPrefix()).thenReturn("/file/");
    spaceRepository = mock(SpaceRepository.class);
    groupRepository = mock(GroupRepository.class);
    userGroupRepository = mock(UserGroupRepository.class);
    userRepository = mock(UserRepository.class);
    service = new FileUploadService(storageService, mock(FileRepository.class), fileConfig,
        spaceRepository, groupRepository, userGroupRepository, userRepository);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
    RequestContextHolder.resetRequestAttributes();
  }

  private void loginAs(UserRoleType role) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId(1L).setUid("U1").setRole(role));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }

  private MockMultipartFile image() {
    return new MockMultipartFile("file", "a.png", "image/png", new byte[10]);
  }

  @Test
  void uploadAvatar_rejectsNonImage() {
    MockMultipartFile file = new MockMultipartFile("file", "a.txt", "text/plain", new byte[10]);
    assertThrows(Exception.class, () -> service.uploadAvatar(file, "SPACE", "S1"));
  }

  @Test
  void uploadAvatar_userUploadsToOwnFixedPath() {
    FileInfo info = service.uploadAvatar(image(), "USER", null);
    verify(storageService).storeAvatar(any(), eq("U1"));
    assertTrue(info.getUrl().startsWith("/file/avatars/"));
  }

  @Test
  void uploadAvatar_spaceRequiresAdmin() {
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setId(10L);
    space.setUid("S1");
    when(spaceRepository.getSpace("S1")).thenReturn(space);
    assertThrows(Exception.class, () -> service.uploadAvatar(image(), "SPACE", "S1"));
  }

  @Test
  void uploadAvatar_spaceAdminUploadsToFixedPath() {
    loginAs(UserRoleType.ADMIN);
    SpaceRepositoryModel space = new SpaceRepositoryModel();
    space.setId(10L);
    space.setUid("S1");
    when(spaceRepository.getSpace("S1")).thenReturn(space);
    FileInfo info = service.uploadAvatar(image(), "SPACE", "S1");
    assertTrue(info.getUrl().startsWith("/file/avatars/"));
  }

  @Test
  void uploadAvatar_botRequiresAdmin() {
    assertThrows(Exception.class, () -> service.uploadAvatar(image(), "BOT", null));
  }

  @Test
  void uploadAvatar_botUsesBotUid() {
    loginAs(UserRoleType.ADMIN);
    UserRepositoryModel bot = new UserRepositoryModel();
    bot.setId(2L);
    bot.setUid("BOT1");
    when(userRepository.getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT))
        .thenReturn(bot);
    service.uploadAvatar(image(), "BOT", null);
    verify(storageService).storeAvatar(any(), eq("BOT1"));
  }

  @Test
  void uploadAvatar_groupRequiresOwnerOrAdmin() {
    GroupRepositoryModel group = new GroupRepositoryModel();
    group.setId(7L);
    group.setUid("G1");
    when(groupRepository.getGroupList(any())).thenReturn(List.of(group));
    UserGroupRepositoryModel rel = new UserGroupRepositoryModel();
    rel.setUserId(1L);
    rel.setGroupId(7L);
    rel.setRole(GroupRoleType.MEMBER);
    when(userGroupRepository.getUserGroupList(any())).thenReturn(List.of(rel));
    assertThrows(Exception.class, () -> service.uploadAvatar(image(), "GROUP", "G1"));
  }

  @Test
  void uploadAvatar_groupOwnerUploads() {
    GroupRepositoryModel group = new GroupRepositoryModel();
    group.setId(7L);
    group.setUid("G1");
    when(groupRepository.getGroupList(any())).thenReturn(List.of(group));
    UserGroupRepositoryModel rel = new UserGroupRepositoryModel();
    rel.setUserId(1L);
    rel.setGroupId(7L);
    rel.setRole(GroupRoleType.OWNER);
    when(userGroupRepository.getUserGroupList(any())).thenReturn(List.of(rel));
    FileInfo info = service.uploadAvatar(image(), "GROUP", "G1");
    assertEquals("image/png", info.getMimeType());
  }
}
