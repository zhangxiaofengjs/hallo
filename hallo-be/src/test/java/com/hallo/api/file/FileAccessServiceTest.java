package com.hallo.api.file;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.DocumentNodeType;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.file.service.FileAccessContext;
import com.hallo.api.file.service.FileAccessService;
import com.hallo.api.message.mapper.MessageFileAccessMapper;
import com.hallo.api.shared.mapper.model.DocumentNodeRepositoryModel;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.DocumentNodeRepositoryParam;
import com.hallo.api.shared.repository.DocumentNodeRepository;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.context.SpaceScope;
import com.hallo.fw.exception.BizException;

class FileAccessServiceTest {
  private static final long SPACE_ID = 10L;
  private static final long OWNER_ID = 7L;
  private static final long OTHER_ID = 8L;
  private static final long THIRD_ID = 9L;

  private UserSpaceRepository userSpaceRepository;
  private DocumentNodeRepository documentNodeRepository;
  private FileRepository fileRepository;
  private MessageFileAccessMapper messageFileAccessMapper;
  private FileAccessService service;

  /** 当前用例可见的节点集合：充当库里的「祖先链」 */
  private final List<DocumentNodeRepositoryModel> chain = new ArrayList<>();
  /** 按物理文件反查到的节点 */
  private final List<DocumentNodeRepositoryModel> nodesByFile = new ArrayList<>();

  @BeforeEach
  void setUp() {
    userSpaceRepository = mock(UserSpaceRepository.class);
    documentNodeRepository = mock(DocumentNodeRepository.class);
    fileRepository = mock(FileRepository.class);
    messageFileAccessMapper = mock(MessageFileAccessMapper.class);
    chain.clear();
    nodesByFile.clear();
    when(documentNodeRepository.getList(anyList())).thenAnswer(invocation -> chain);
    when(documentNodeRepository.getList(any(DocumentNodeRepositoryParam.class)))
        .thenAnswer(invocation -> nodesByFile);
    service = new FileAccessService(userSpaceRepository, documentNodeRepository, fileRepository,
        messageFileAccessMapper);
  }

  @AfterEach
  void tearDown() {
    SpaceContext.clear();
    RequestContextHolder.resetRequestAttributes();
  }

  // ---------- helpers ----------

  private static FileAccessContext user(long userId) {
    return new FileAccessContext(userId, false, false);
  }

  private static FileAccessContext spaceAdmin(long userId) {
    return new FileAccessContext(userId, false, true);
  }

  private static FileAccessContext globalAdmin(long userId) {
    return new FileAccessContext(userId, true, false);
  }

  private static DocumentNodeRepositoryModel root(Long id) {
    return new DocumentNodeRepositoryModel().setId(id).setUid("U" + id).setSpaceId(SPACE_ID)
        .setType(DocumentNodeType.FOLDER).setPath("/U" + id).setName("root" + id)
        .setCreatedUserId(OWNER_ID).setPublicVisible(true);
  }

  private static DocumentNodeRepositoryModel folder(Long id, DocumentNodeRepositoryModel parent,
      boolean publicVisible) {
    return new DocumentNodeRepositoryModel().setId(id).setUid("U" + id).setSpaceId(SPACE_ID)
        .setType(DocumentNodeType.FOLDER).setParentId(parent.getId())
        .setPath(parent.getPath() + "/U" + id).setName("dir" + id).setCreatedUserId(OWNER_ID)
        .setPublicVisible(publicVisible);
  }

  private static DocumentNodeRepositoryModel file(Long id, DocumentNodeRepositoryModel parent,
      Long ownerId) {
    return new DocumentNodeRepositoryModel().setId(id).setUid("U" + id).setSpaceId(SPACE_ID)
        .setType(DocumentNodeType.FILE).setParentId(parent.getId())
        .setPath(parent.getPath() + "/U" + id).setName("file" + id).setFileId(1000L + id)
        .setCreatedUserId(ownerId).setPublicVisible(true);
  }

  private void givenChain(DocumentNodeRepositoryModel... nodes) {
    chain.clear();
    chain.addAll(List.of(nodes));
  }

  private static FileRepositoryModel fileRecord(String uid, Long id) {
    return new FileRepositoryModel().setId(id).setUid(uid).setSpaceId(SPACE_ID);
  }

  private void loginAs(long userId, UserRoleType role) {
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setAttribute(SecurityContext.REQUEST_KEY_LOGIN_USER,
        new User().setId(userId).setUid("U" + userId).setRole(role));
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    SpaceContext.set(new SpaceScope(SPACE_ID, "SPACE"));
  }

  private void membershipOf(SpaceRoleType role) {
    when(userSpaceRepository.getList(any())).thenReturn(
        List.of(new UserSpaceRepositoryModel().setUserId(OWNER_ID).setSpaceId(SPACE_ID)
            .setRole(role)));
  }

  // ---------- 可见性 ----------

  @Test
  void publicRootFileVisibleToEverySpaceMember() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel file = file(2L, root, OWNER_ID);
    givenChain(root, file);

    assertTrue(service.canViewNode(user(THIRD_ID), file));
  }

  @Test
  void nonPublicFolderHidesDescendants() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel salary = folder(2L, root, false);
    DocumentNodeRepositoryModel file = file(3L, salary, OWNER_ID);
    givenChain(root, salary, file);

    assertFalse(service.canViewNode(user(THIRD_ID), file));
    assertFalse(service.canViewNode(user(OWNER_ID), file));
  }

  @Test
  void anyNonPublicAncestorHidesDescendants() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel secret = folder(2L, root, false);
    DocumentNodeRepositoryModel salary = folder(3L, secret, true);
    DocumentNodeRepositoryModel file = file(4L, salary, OWNER_ID);
    givenChain(root, secret, salary, file);

    assertFalse(service.canViewNode(user(OTHER_ID), file));
  }

  @Test
  void spaceAdminAndGlobalAdminSeeNonPublicNodes() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel secret = folder(2L, root, false);
    DocumentNodeRepositoryModel file = file(3L, secret, OWNER_ID);
    givenChain(root, secret, file);

    assertTrue(service.canViewNode(spaceAdmin(THIRD_ID), file));
    assertTrue(service.canViewNode(globalAdmin(THIRD_ID), file));
  }

  @Test
  void trashedNodeIsNotVisible() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel file = file(2L, root, OWNER_ID).setDeletedBatch("B1");
    givenChain(root, file);

    assertFalse(service.canViewNode(user(OTHER_ID), file));
    // 回收站列表按同一套可见性规则展示
    assertTrue(service.canViewTrashedNodes(user(OTHER_ID), List.of(file)).contains(2L));
  }

  @Test
  void purgeRequiresOwnerOrAdmin() {
    DocumentNodeRepositoryModel file = file(1L, root(1L), OWNER_ID).setDeletedBatch("B1");

    assertTrue(service.canPurgeNode(user(OWNER_ID), file));
    assertFalse(service.canPurgeNode(user(OTHER_ID), file));
    assertTrue(service.canPurgeNode(spaceAdmin(OTHER_ID), file));
    assertTrue(service.canPurgeNode(globalAdmin(OTHER_ID), file));
  }

  @Test
  void unknownNodeOrMissingChainIsNotVisible() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel file = file(2L, root, OWNER_ID);

    assertFalse(service.canViewNode(user(OTHER_ID), null));
    assertTrue(service.canViewNodes(null, List.of(file)).isEmpty());
    // 祖先链缺失：父节点找不到，按 fail-closed 处理
    assertFalse(service.canViewNode(user(OTHER_ID), file));
  }

  @Test
  void rootWithoutParentInChainIsVisible() {
    DocumentNodeRepositoryModel root = root(1L);
    givenChain(root);

    assertTrue(service.canViewNode(user(THIRD_ID), root));
  }

  @Test
  void nonPublicRootIsInvisibleToMembers() {
    DocumentNodeRepositoryModel root = root(1L).setPublicVisible(false);
    givenChain(root);

    assertFalse(service.canViewNode(user(OWNER_ID), root));
    assertFalse(service.canViewNode(user(THIRD_ID), root));
    assertTrue(service.canViewNode(spaceAdmin(OWNER_ID), root));
  }

  // ---------- 改名 / 删除 / 覆盖 ----------

  @Test
  void ownerCanRenameAndDeleteOwnNode() {
    DocumentNodeRepositoryModel file = file(1L, root(1L), OWNER_ID);

    assertTrue(service.canRenameNode(user(OWNER_ID), file));
    assertTrue(service.canDeleteNode(user(OWNER_ID), file));
  }

  @Test
  void nonOwnerCannotManageOthersNode() {
    DocumentNodeRepositoryModel file = file(1L, root(1L), OWNER_ID);

    assertFalse(service.canRenameNode(user(OTHER_ID), file));
    assertFalse(service.canDeleteNode(user(OTHER_ID), file));
  }

  @Test
  void spaceAdminCanDeleteButNotRename() {
    DocumentNodeRepositoryModel file = file(1L, root(1L), OWNER_ID);

    assertFalse(service.canRenameNode(spaceAdmin(OTHER_ID), file));
    assertTrue(service.canDeleteNode(spaceAdmin(OTHER_ID), file));
  }

  @Test
  void globalAdminCanDeleteButNotRename() {
    DocumentNodeRepositoryModel file = file(1L, root(1L), OWNER_ID);

    assertFalse(service.canRenameNode(globalAdmin(OTHER_ID), file));
    assertTrue(service.canDeleteNode(globalAdmin(OTHER_ID), file));
  }

  @Test
  void trashedNodeCannotBeManaged() {
    DocumentNodeRepositoryModel file = file(1L, root(1L), OWNER_ID).setDeletedBatch("B1");

    assertFalse(service.canRenameNode(user(OWNER_ID), file));
    assertFalse(service.canDeleteNode(user(OWNER_ID), file));
  }

  @Test
  void nullArgumentsAreNotManageable() {
    assertFalse(service.canViewNode(user(OTHER_ID), null));
    assertFalse(service.canRenameNode(user(OTHER_ID), null));
    assertFalse(service.canDeleteNode(user(OTHER_ID), null));
  }

  // ---------- 物理文件下载 ----------

  @Test
  void canViewRejectsSpaceMemberWhenFileHasNoAccessibleMessage() {
    loginAs(OWNER_ID, UserRoleType.USER);
    membershipOf(SpaceRoleType.MEMBER);
    when(fileRepository.getFile("F1")).thenReturn(fileRecord("F1", 1L));

    assertFalse(service.canView("F1"));
  }

  @Test
  void canViewAllowsSpaceMemberWhenAccessibleMessageReferencesFile() {
    loginAs(OWNER_ID, UserRoleType.USER);
    membershipOf(SpaceRoleType.MEMBER);
    when(fileRepository.getFile("F1")).thenReturn(fileRecord("F1", 1L));
    when(messageFileAccessMapper.existsAccessibleFile("F1", OWNER_ID, SPACE_ID)).thenReturn(true);

    assertTrue(service.canView("F1"));
  }

  @Test
  void canViewAllowsUploaderWithoutDocumentNode() {
    loginAs(OWNER_ID, UserRoleType.USER);
    membershipOf(SpaceRoleType.MEMBER);
    when(fileRepository.getFile("F1")).thenReturn(fileRecord("F1", 1L).setUserId(OWNER_ID));

    assertTrue(service.canView("F1"));
  }

  @Test
  void canViewRejectsUnknownFileAndNonMember() {
    loginAs(OWNER_ID, UserRoleType.USER);
    when(userSpaceRepository.getList(any())).thenReturn(List.of());

    assertFalse(service.canView("missing"));

    when(fileRepository.getFile("F1")).thenReturn(fileRecord("F1", 1L));
    assertFalse(service.canView("F1"));
  }

  @Test
  void canViewFollowsNodeVisibilityWhenFileIsReferenced() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel file = file(3L, root, OWNER_ID);
    givenChain(root, file);
    nodesByFile.add(file);
    when(fileRepository.getFile("F3")).thenReturn(fileRecord("F3", 1003L));
    loginAs(THIRD_ID, UserRoleType.USER);
    membershipOf(SpaceRoleType.MEMBER);

    assertTrue(service.canView("F3"));

    file.setPublicVisible(false);
    assertFalse(service.canView("F3"));
  }

  @Test
  void canViewRejectsFileWhoseNodesAreAllTrashed() {
    DocumentNodeRepositoryModel root = root(1L);
    DocumentNodeRepositoryModel file = file(2L, root, OWNER_ID).setDeletedBatch("B1");
    givenChain(root, file);
    nodesByFile.add(file);
    when(fileRepository.getFile("F2")).thenReturn(fileRecord("F2", 1002L));
    loginAs(OTHER_ID, UserRoleType.USER);
    membershipOf(SpaceRoleType.MEMBER);

    assertFalse(service.canView("F2"));
  }

  // ---------- loadContext ----------

  @Test
  void loadContextRejectsNonMember() {
    loginAs(OWNER_ID, UserRoleType.USER);
    when(userSpaceRepository.getList(any())).thenReturn(List.of());

    assertThrows(BizException.class, () -> service.loadContext(SPACE_ID));
  }

  @Test
  void loadContextMarksSpaceAdmin() {
    loginAs(OWNER_ID, UserRoleType.USER);
    membershipOf(SpaceRoleType.ADMIN);

    FileAccessContext ctx = service.loadContext(SPACE_ID);

    assertEquals(Long.valueOf(OWNER_ID), ctx.userId());
    assertFalse(ctx.globalAdmin());
    assertTrue(ctx.spaceAdmin());
  }

  @Test
  void loadContextWorksWithoutSpaceContext() {
    loginAs(OWNER_ID, UserRoleType.USER);
    SpaceContext.clear();
    membershipOf(SpaceRoleType.MEMBER);

    FileAccessContext ctx = service.loadContext(SPACE_ID);

    assertEquals(Long.valueOf(OWNER_ID), ctx.userId());
    assertFalse(ctx.spaceAdmin());
  }

  @Test
  void loadContextOwnerIsSpaceAdmin() {
    loginAs(OWNER_ID, UserRoleType.USER);
    membershipOf(SpaceRoleType.OWNER);

    assertTrue(service.loadContext(SPACE_ID).spaceAdmin());
  }

  @Test
  void loadContextGlobalAdminDoesNotNeedMembership() {
    loginAs(OTHER_ID, UserRoleType.ADMIN);
    when(userSpaceRepository.getList(any())).thenReturn(List.of());

    FileAccessContext ctx = service.loadContext(SPACE_ID);

    assertTrue(ctx.globalAdmin());
    assertFalse(ctx.spaceAdmin());
  }

  @Test
  void loadContextWithoutLoginUserIsEmpty() {
    assertNull(service.loadContext(SPACE_ID));
  }
}
