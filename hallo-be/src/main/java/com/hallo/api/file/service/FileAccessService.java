package com.hallo.api.file.service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;

import com.hallo.api.common.dto.User;
import com.hallo.api.common.enums.SpaceRoleType;
import com.hallo.api.common.enums.UserRoleType;
import com.hallo.api.message.mapper.MessageFileAccessMapper;
import com.hallo.api.shared.mapper.model.DocumentNodeRepositoryModel;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.model.UserSpaceRepositoryModel;
import com.hallo.api.shared.mapper.parameter.DocumentNodeRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserSpaceRepositoryParam;
import com.hallo.api.shared.repository.DocumentNodeRepository;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.api.shared.repository.UserSpaceRepository;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

/**
 * TODO 权限未仔细做 二期再说
 * 文件访问判定：物理文件下载可见性、文件库节点可见性、改名/删除/覆盖权限。
 * <p>
 * 判定只依赖 {@link FileAccessContext}，不直接读登录态，便于批量与单测复用。
 */
@Service
@RequiredArgsConstructor
public class FileAccessService {
  private static final String PATH_SEPARATOR = "/";

  private final UserSpaceRepository userSpaceRepository;
  private final DocumentNodeRepository documentNodeRepository;
  private final FileRepository fileRepository;
  private final MessageFileAccessMapper messageFileAccessMapper;

  // ---------- 登录身份 ----------

  /**
   * 构建当前登录人在指定空间内的访问上下文。
   * <p>
   * 必须显式传 spaceId：{@code /file/**} 下载请求没有 {@code X-Space-Uid}，
   * 只能用文件记录上的 {@code c_space_id}。
   *
   * @return 未登录时返回 null；非空间成员抛出业务异常（fail-closed）
   */
  public FileAccessContext loadContext(Long spaceId) {
    User user = SecurityContext.getUser();
    if (user == null || user.getId() == null) {
      return null;
    }
    Long userId = user.getId();
    boolean globalAdmin = UserRoleType.ADMIN.equals(user.getRole());
    if (spaceId == null) {
      return new FileAccessContext(userId, globalAdmin, false);
    }
    SpaceRoleType spaceRole = getSpaceRole(spaceId, userId);
    if (spaceRole == null && !globalAdmin) {
      throw new BizException("无权访问该空间文件");
    }
    boolean spaceAdmin = SpaceRoleType.ADMIN.equals(spaceRole) || SpaceRoleType.OWNER.equals(spaceRole);
    return new FileAccessContext(userId, globalAdmin, spaceAdmin);
  }

  private SpaceRoleType getSpaceRole(Long spaceId, Long userId) {
    return userSpaceRepository
        .getList(new UserSpaceRepositoryParam().setUserId(userId).setSpaceId(spaceId))
        .stream()
        .map(UserSpaceRepositoryModel::getRole)
        .filter(Objects::nonNull)
        .findFirst()
        .orElse(null);
  }

  // ---------- 物理文件下载 ----------

  /**
   * 物理文件是否可下载：上传者、可见文档节点、或当前用户可访问的聊天消息三者任一满足。
   * 聊天文件必须由当前用户能够访问的消息引用。
   */
  public boolean canView(String fileUid) {
    FileRepositoryModel file = fileRepository.getFile(fileUid);
    if (file == null || file.getSpaceId() == null) {
      return false;
    }
    FileAccessContext ctx;
    try {
      ctx = loadContext(file.getSpaceId());
    } catch (BizException e) {
      return false;
    }
    if (ctx == null) {
      return false;
    }
    if (ctx.userId().equals(file.getUserId())) {
      return true;
    }
    List<DocumentNodeRepositoryModel> nodes = documentNodeRepository.getList(
        new DocumentNodeRepositoryParam().setSpaceId(file.getSpaceId()).setFileId(file.getId()));
    if (!nodes.isEmpty() && !canViewNodes(ctx, nodes).isEmpty()) {
      return true;
    }
    return messageFileAccessMapper.existsAccessibleFile(fileUid, ctx.userId(), file.getSpaceId());
  }

  // ---------- 文件库节点 ----------

  public boolean canViewNode(FileAccessContext ctx, DocumentNodeRepositoryModel node) {
    if (node == null || node.getId() == null) {
      return false;
    }
    return canViewNodes(ctx, List.of(node)).contains(node.getId());
  }

  /**
   * 批量可见性：一次取齐祖先链与受限名单，避免逐节点查库。
   *
   * @return 可见节点 id 集合
   */
  public Set<Long> canViewNodes(FileAccessContext ctx, List<DocumentNodeRepositoryModel> nodes) {
    return filterVisible(ctx, nodes, false);
  }

  /**
   * 回收站批量可见性：与正常节点同规则，只是不排除已删除节点。
   */
  public Set<Long> canViewTrashedNodes(FileAccessContext ctx,
      List<DocumentNodeRepositoryModel> nodes) {
    return filterVisible(ctx, nodes, true);
  }

  private Set<Long> filterVisible(FileAccessContext ctx, List<DocumentNodeRepositoryModel> nodes,
      boolean includeDeleted) {
    if (ctx == null || ctx.userId() == null || nodes == null || nodes.isEmpty()) {
      return Set.of();
    }
    Set<Long> visible = new HashSet<>();
    Map<Long, List<DocumentNodeRepositoryModel>> pendingBySpace = new HashMap<>();
    for (DocumentNodeRepositoryModel node : nodes) {
      if (node == null || node.getId() == null) {
        continue;
      }
      if (ctx.globalAdmin()) {
        visible.add(node.getId());
        continue;
      }
      if ((!includeDeleted && node.isDeleted()) || node.getSpaceId() == null) {
        continue;
      }
      pendingBySpace.computeIfAbsent(node.getSpaceId(), key -> new ArrayList<>()).add(node);
    }
    pendingBySpace.forEach((spaceId, pending) -> visible.addAll(visibleInSpace(ctx, pending)));
    return visible;
  }

  private Set<Long> visibleInSpace(FileAccessContext ctx,
      List<DocumentNodeRepositoryModel> target) {
    Set<String> uids = new HashSet<>();
    for (DocumentNodeRepositoryModel node : target) {
      if (node.getUid() != null) {
        uids.add(node.getUid());
      }
      uids.addAll(pathUids(node.getPath()));
    }
    List<DocumentNodeRepositoryModel> chain = new ArrayList<>(documentNodeRepository.getList(new ArrayList<>(uids)));
    Set<Long> chainIds = new HashSet<>();
    for (DocumentNodeRepositoryModel node : chain) {
      chainIds.add(node.getId());
    }
    for (DocumentNodeRepositoryModel node : target) {
      if (chainIds.add(node.getId())) {
        chain.add(node);
      }
    }
    NodeVisibilityIndex index = NodeVisibilityIndex.of(chain);
    Set<Long> result = new HashSet<>();
    for (DocumentNodeRepositoryModel node : target) {
      if (index.isVisible(ctx, node.getId())) {
        result.add(node.getId());
      }
    }
    return result;
  }

  private static List<String> pathUids(String path) {
    if (path == null || path.isBlank()) {
      return List.of();
    }
    List<String> uids = new ArrayList<>();
    for (String part : path.split(PATH_SEPARATOR)) {
      if (!part.isBlank()) {
        uids.add(part);
      }
    }
    return uids;
  }

  /** 改名只允许条目创建者。 */
  public boolean canRenameNode(FileAccessContext ctx, DocumentNodeRepositoryModel node) {
    if (!canTouch(ctx, node)) {
      return false;
    }
    return ctx.userId().equals(node.getCreatedUserId());
  }

  /** 删除：创建者可删；空间管理员可删他人条目。 */
  public boolean canDeleteNode(FileAccessContext ctx, DocumentNodeRepositoryModel node) {
    if (!canTouch(ctx, node)) {
      return false;
    }
    if (ctx.userId().equals(node.getCreatedUserId())) {
      return true;
    }
    return ctx.globalAdmin() || ctx.spaceAdmin();
  }

  /**
   * 彻底删除：回收站里的节点已不是「正常状态」，故不复用 {@link #canDeleteNode}。
   * 规则与删除一致：创建者或空间管理员。
   */
  public boolean canPurgeNode(FileAccessContext ctx, DocumentNodeRepositoryModel node) {
    if (ctx == null || node == null || ctx.userId() == null) {
      return false;
    }
    if (ctx.userId().equals(node.getCreatedUserId())) {
      return true;
    }
    return ctx.globalAdmin() || ctx.spaceAdmin();
  }

  /** 正常状态的节点（回收站走专门接口）。 */
  public boolean isNormal(DocumentNodeRepositoryModel node) {
    return node != null && !node.isDeleted();
  }

  private boolean canTouch(FileAccessContext ctx, DocumentNodeRepositoryModel node) {
    if (ctx == null || node == null || ctx.userId() == null) {
      return false;
    }
    return isNormal(node);
  }
}
