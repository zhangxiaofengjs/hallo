package com.hallo.api.file.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.common.enums.DocumentNodeType;
import com.hallo.api.components.file.LocalFileStorageService;
import com.hallo.api.file.dto.DocumentNodeInfo;
import com.hallo.api.shared.mapper.model.DocumentNodeRepositoryModel;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.parameter.DocumentNodeRepositoryParam;
import com.hallo.api.shared.repository.DocumentNodeRepository;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;

import lombok.RequiredArgsConstructor;

/**
 * 文件库业务：目录浏览、新建、上传（同名覆盖）、重命名、删除/回收站。
 * <p>
 * 权限判定统一委托 {@link FileAccessService}；本类只负责编排与数据组装。
 */
@Service
@RequiredArgsConstructor
public class DocumentService {

  private final DocumentNodeRepository documentNodeRepository;
  private final FileAccessService fileAccessService;
  private final FileRepository fileRepository;
  private final LocalFileStorageService fileStorageService;

  // ---------- 浏览 ----------

  public List<DocumentNodeInfo> listRoots() {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    List<DocumentNodeRepositoryModel> roots = documentNodeRepository.getList(
        new DocumentNodeRepositoryParam().setSpaceId(spaceId).setRootOnly(true).setDeleted(false));

    // TODO 权限未仔细做 二期再说
    Set<Long> visible = fileAccessService.canViewNodes(ctx, roots);
    List<DocumentNodeRepositoryModel> result = roots.stream()
        .filter(node -> visible.contains(node.getId()))
        .toList();
    return toInfos(result, null);
  }

  public List<DocumentNodeInfo> listChildren(String parentUid, String keyword) {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    DocumentNodeRepositoryModel parent = requireNode(spaceId, parentUid);
    if (!parent.isFolder()) {
      throw new BizException("目标不是文件夹");
    }
    if (!fileAccessService.canViewNode(ctx, parent)) {
      throw new BizException("无权访问该目录");
    }

    List<DocumentNodeRepositoryModel> children = documentNodeRepository.getList(
        new DocumentNodeRepositoryParam()
            .setParentId(parent.getId())
            .setDeleted(false)
            .setNameLike(keyword == null || keyword.isBlank() ? null : keyword.trim()));
    Set<Long> visible = fileAccessService.canViewNodes(ctx, children);
    List<DocumentNodeRepositoryModel> visibleChildren = children.stream()
        .filter(node -> visible.contains(node.getId()))
        .toList();

    return toInfos(visibleChildren, parent.getUid());
  }

  public DocumentNodeInfo createFolder(String parentUid, String name) {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    DocumentNodeRepositoryModel parent = resolveParent(spaceId, ctx, parentUid);
    String folderName = normalizeName(name);

    Long parentId = parent == null ? null : parent.getId();
    if (findChild(spaceId, parentId, folderName) != null) {
      throw new BizException("已存在同名的文件或文件夹");
    }

    String uid = UUID.randomUUID().toString();
    DocumentNodeRepositoryModel model = new DocumentNodeRepositoryModel()
        .setUid(uid)
        .setType(DocumentNodeType.FOLDER)
        .setName(folderName)
        .setPublicVisible(true)
        .setCreatedUserId(SecurityContext.getUserId())
        .setUpdatedUserId(SecurityContext.getUserId());
    if (parent == null) {
      model.setPath("/" + uid);
    } else {
      model.setParentId(parent.getId())
          .setPath(parent.getPath() + "/" + uid);
    }
    documentNodeRepository.add(model);
    return toInfo(documentNodeRepository.getNode(model.getId()), null, null);
  }

  /**
   * 上传到目录（parentUid 为空 = 根目录，文件本身成为一个根节点）。
   * <p>
   * 同名规则：撞到同名的自己的文件直接覆盖内容；撞到别人的文件或同名文件夹一律报错。
   */
  public DocumentNodeInfo upload(String parentUid, MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BizException("请选择要上传的文件");
    }
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    DocumentNodeRepositoryModel parent = resolveParent(spaceId, ctx, parentUid);
    String fileName = normalizeName(originalName(file));

    Long parentId = parent == null ? null : parent.getId();
    DocumentNodeRepositoryModel existing = findChild(spaceId, parentId, fileName);
    if (existing != null) {
      return overwrite(spaceId, ctx, existing, file, fileName);
    }

    FileRepositoryModel physical = storePhysical(spaceId, file, fileName);
    String uid = UUID.randomUUID().toString();
    DocumentNodeRepositoryModel model = new DocumentNodeRepositoryModel()
        .setUid(uid)
        .setType(DocumentNodeType.FILE)
        .setName(fileName)
        .setFileId(physical.getId())
        .setPublicVisible(true)
        .setCreatedUserId(SecurityContext.getUserId())
        .setUpdatedUserId(SecurityContext.getUserId());
    if (parent == null) {
      model.setPath("/" + uid);
    } else {
      model.setParentId(parent.getId())
          .setPath(parent.getPath() + "/" + uid);
    }
    documentNodeRepository.add(model);
    return toInfo(documentNodeRepository.getNode(model.getId()), physical, null);
  }

  private DocumentNodeInfo overwrite(Long spaceId, FileAccessContext ctx,
      DocumentNodeRepositoryModel existing, MultipartFile file, String fileName) {
    if (existing.isFolder()) {
      throw new BizException("已存在同名文件夹");
    }
    if (!ctx.userId().equals(existing.getCreatedUserId())) {
      throw new BizException("已存在同名文件");
    }
    Long oldFileId = existing.getFileId();
    FileRepositoryModel physical = storePhysical(spaceId, file, fileName);
    documentNodeRepository.update(existing
        .setFileId(physical.getId())
        .setUpdatedUserId(SecurityContext.getUserId()));
    // 旧物理文件若无其他节点引用则一并清理，避免磁盘与 t_file 留垃圾
    deletePhysicalIfUnreferenced(spaceId, oldFileId);
    return toInfo(documentNodeRepository.getNode(existing.getId()), physical, null);
  }

  public void rename(String uid, String name) {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    DocumentNodeRepositoryModel node = requireNode(spaceId, uid);
    if (!fileAccessService.canRenameNode(ctx, node)) {
      throw new BizException("无权重命名该条目");
    }
    String newName = normalizeName(name);
    DocumentNodeRepositoryModel sameName = findChild(spaceId, node.getParentId(), newName);
    if (sameName != null && !sameName.getId().equals(node.getId())) {
      throw new BizException("已存在同名的文件或文件夹");
    }
    documentNodeRepository.update(node
        .setName(newName)
        .setUpdatedUserId(SecurityContext.getUserId()));
  }

  /**
   * 删除：整棵子树（文件夹下所有子孙节点）共用一个批次号进入回收站。
   *
   * @return 批次号
   */
  public String remove(String uid) {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    DocumentNodeRepositoryModel node = requireNode(spaceId, uid);
    if (node.isDeleted()) {
      throw new BizException("该条目已在回收站");
    }
    if (!fileAccessService.canDeleteNode(ctx, node)) {
      throw new BizException("无权删除该条目");
    }
    List<DocumentNodeRepositoryModel> nodes = documentNodeRepository
        .getSubNodes(spaceId, node.getPath()).stream()
        .filter(item -> !item.isDeleted())
        .toList();
    String batch = UUID.randomUUID().toString();
    Long userId = SecurityContext.getUserId();
    LocalDateTime deletedTime = LocalDateTime.now();
    for (DocumentNodeRepositoryModel item : nodes) {
      documentNodeRepository.update(item.setDeletedBatch(batch)
          .setDeletedTime(deletedTime)
          .setUpdatedUserId(userId));
    }
    return batch;
  }

  public List<DocumentNodeInfo> listTrash() {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    List<DocumentNodeRepositoryModel> trashed = new ArrayList<>(documentNodeRepository.getTrashNodes(spaceId));
    Set<Long> visible = fileAccessService.canViewTrashedNodes(ctx, trashed);
    // 同一批次里，父节点也在回收站时只展示最上层那条，避免整棵子树铺满列表
    Map<Long, String> batchByNode = new HashMap<>();
    for (DocumentNodeRepositoryModel node : trashed) {
      batchByNode.put(node.getId(), node.getDeletedBatch());
    }
    List<DocumentNodeRepositoryModel> visibleTrashed = trashed.stream()
        .filter(node -> visible.contains(node.getId()))
        .filter(node -> {
          String parentBatch = batchByNode.get(node.getParentId());
          return parentBatch == null || !parentBatch.equals(node.getDeletedBatch());
        })
        .sorted(Comparator.comparing(DocumentNodeRepositoryModel::getDeletedTime,
            Comparator.nullsLast(Comparator.reverseOrder())))
        .toList();

    return toInfos(visibleTrashed, null);
  }

  public void restore(String batch) {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    List<DocumentNodeRepositoryModel> nodes = requireBatch(spaceId, batch);
    Set<Long> visible = fileAccessService.canViewTrashedNodes(ctx, nodes);
    if (visible.size() < nodes.size()) {
      throw new BizException("无权还原该批次");
    }
    Long userId = SecurityContext.getUserId();
    for (DocumentNodeRepositoryModel node : nodes) {
      documentNodeRepository.update(node.setDeletedBatch(null)
          .setDeletedTime(null)
          .setUpdatedUserId(userId));
    }
  }

  public void purge(String batch) {
    Long spaceId = SpaceContext.requireSpaceId();
    FileAccessContext ctx = fileAccessService.loadContext(spaceId);
    List<DocumentNodeRepositoryModel> nodes = requireBatch(spaceId, batch);
    for (DocumentNodeRepositoryModel node : nodes) {
      if (!fileAccessService.canPurgeNode(ctx, node)) {
        throw new BizException("无权彻底删除该批次");
      }
    }

    List<Long> fileIds = nodes.stream()
        .map(DocumentNodeRepositoryModel::getFileId)
        .filter(Objects::nonNull)
        .distinct()
        .toList();
    documentNodeRepository.delete(
        nodes.stream().map(DocumentNodeRepositoryModel::getId).toList());

    for (Long fileId : fileIds) {
      deletePhysicalIfUnreferenced(spaceId, fileId);
    }
  }

  /** 物理文件被最后一个节点释放后，删 t_file 记录 + 磁盘文件 */
  private void deletePhysicalIfUnreferenced(Long spaceId, Long fileId) {
    if (fileId == null) {
      return;
    }
    if (!documentNodeRepository.getList(new DocumentNodeRepositoryParam()
        .setSpaceId(spaceId)
        .setFileId(fileId)).isEmpty()) {
      return;
    }
    FileRepositoryModel physical = fileRepository.getFile(fileId);
    if (physical == null) {
      return;
    }
    fileRepository.delete(fileId);
    fileStorageService.delete(physical.getRelativePath());
  }

  private DocumentNodeRepositoryModel resolveParent(Long spaceId, FileAccessContext ctx,
      String parentUid) {
    if (parentUid == null || parentUid.isBlank()) {
      return null;
    }
    DocumentNodeRepositoryModel parent = requireNode(spaceId, parentUid);
    if (!parent.isFolder()) {
      throw new BizException("目标不是文件夹");
    }
    if (!fileAccessService.canViewNode(ctx, parent)) {
      throw new BizException("无权访问该目录");
    }
    return parent;
  }

  private DocumentNodeRepositoryModel requireNode(Long spaceId, String uid) {
    if (uid == null || uid.isBlank()) {
      throw new BizException("文件不存在");
    }
    DocumentNodeRepositoryModel node = documentNodeRepository.getNode(uid);
    if (node == null || !spaceId.equals(node.getSpaceId())) {
      throw new BizException("文件不存在");
    }
    return node;
  }

  /** 同一父节点下按名称查（忽略大小写），用于重名判定与覆盖；parentId 为空即查根节点 */
  private DocumentNodeRepositoryModel findChild(Long spaceId, Long parentId, String name) {
    DocumentNodeRepositoryParam param = new DocumentNodeRepositoryParam()
        .setSpaceId(spaceId)
        .setName(name)
        .setDeleted(false);
    if (parentId == null) {
      param.setRootOnly(true);
    } else {
      param.setParentId(parentId);
    }
    List<DocumentNodeRepositoryModel> list = documentNodeRepository.getList(param);
    return list.size() == 1 ? list.get(0) : null;
  }

  private List<DocumentNodeRepositoryModel> requireBatch(Long spaceId, String batch) {
    if (batch == null || batch.isBlank()) {
      throw new BizException("回收站批次不存在");
    }
    List<DocumentNodeRepositoryModel> nodes = documentNodeRepository.getList(
        new DocumentNodeRepositoryParam().setSpaceId(spaceId).setBatch(batch));
    if (nodes.isEmpty()) {
      throw new BizException("回收站批次不存在");
    }
    return nodes;
  }

  private FileRepositoryModel storePhysical(Long spaceId, MultipartFile file, String fileName) {
    String relativePath = fileStorageService.store(file);
    FileRepositoryModel physical = new FileRepositoryModel()
        .setUid(UUID.randomUUID().toString())
        .setUserId(SecurityContext.getUserId())
        .setFileName(fileName)
        .setRelativePath(relativePath)
        .setFileSize(file.getSize())
        .setMimeType(file.getContentType())
        .setCreatedUserId(SecurityContext.getUserId())
        .setUpdatedUserId(SecurityContext.getUserId())
        .setSpaceId(spaceId);
    fileRepository.add(physical);
    return physical;
  }

  private String originalName(MultipartFile file) {
    String name = file.getOriginalFilename();
    if (name == null || name.isBlank()) {
      return "未命名文件";
    }
    // 部分浏览器会带客户端的路径，只取文件名部分
    int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
    return slash >= 0 ? name.substring(slash + 1) : name;
  }

  private String normalizeName(String name) {
    if (name == null || name.isBlank()) {
      throw new BizException("名称不能为空");
    }
    String value = name.trim();
    if (value.length() > 255) {
      throw new BizException("名称不能超过255个字符");
    }
    if (value.contains("/") || value.contains("\\")) {
      throw new BizException("名称不能包含斜杠");
    }
    return value;
  }

  private List<DocumentNodeInfo> toInfos(List<DocumentNodeRepositoryModel> nodes,
      String parentUid) {
    if (nodes == null || nodes.isEmpty()) {
      return List.of();
    }
    List<Long> fileIds = nodes.stream()
        .map(DocumentNodeRepositoryModel::getFileId)
        .filter(Objects::nonNull)
        .distinct()
        .toList();
    Map<Long, FileRepositoryModel> files = new HashMap<>();
    for (FileRepositoryModel file : fileRepository.getFiles(fileIds)) {
      files.put(file.getId(), file);
    }
    List<DocumentNodeInfo> result = new ArrayList<>(nodes.size());
    for (DocumentNodeRepositoryModel node : nodes) {
      result.add(toInfo(node, files.get(node.getFileId()), parentUid));
    }
    return result;
  }

  private DocumentNodeInfo toInfo(DocumentNodeRepositoryModel node, FileRepositoryModel file,
      String parentUid) {
    LocalDateTime deletedTime = node.getDeletedTime();
    return new DocumentNodeInfo()
        .setUid(node.getUid())
        .setParentUid(parentUid)
        .setType(node.getType() == null ? null : node.getType().getValue())
        .setName(node.getName())
        .setFileUid(file == null ? null : file.getUid())
        .setFileSize(file == null ? null : file.getFileSize())
        .setMimeType(file == null ? null : file.getMimeType())
        .setPublicVisible(Boolean.TRUE.equals(node.getPublicVisible()))
        .setCreatedUserId(node.getCreatedUserId())
        .setCreatedTime(node.getCreatedTime())
        .setUpdatedTime(node.getUpdatedTime())
        .setDeletedBatch(node.getDeletedBatch())
        .setDeletedTime(deletedTime);
  }
}
