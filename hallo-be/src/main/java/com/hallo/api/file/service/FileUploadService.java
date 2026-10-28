package com.hallo.api.file.service;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.api.common.constants.HalloConstants;
import com.hallo.api.common.enums.GroupRoleType;
import com.hallo.api.components.file.LocalFileStorageService;
import com.hallo.api.file.dto.FileInfo;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.model.GroupRepositoryModel;
import com.hallo.api.shared.mapper.model.SpaceRepositoryModel;
import com.hallo.api.shared.mapper.model.UserGroupRepositoryModel;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.GroupRepositoryParam;
import com.hallo.api.shared.mapper.parameter.UserGroupRepositoryParam;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.api.shared.repository.GroupRepository;
import com.hallo.api.shared.repository.SpaceRepository;
import com.hallo.api.shared.repository.UserGroupRepository;
import com.hallo.api.shared.repository.UserRepository;
import com.hallo.fw.config.system.FileConfig;
import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.util.FWPath;
import com.hallo.fw.util.FWString;

import lombok.RequiredArgsConstructor;

/**
 * 文件上传：uuid 散列路径落盘 → 写文件表 → 组装 {@link FileInfo}。
 *
 * <p>
 * 访问地址 {@code /file/{uid}} 与存储路径解耦，不暴露 spaceUid 与真实文件名；
 * 鉴权由 {@code FileAuthInterceptor} 的登录态 cookie + 下载控制器的空间成员校验完成。
 */
@Service
@RequiredArgsConstructor
public class FileUploadService {

  private final LocalFileStorageService fileStorageService;
  private final FileRepository fileRepository;
  private final FileConfig fileConfig;
  private final SpaceRepository spaceRepository;
  private final GroupRepository groupRepository;
  private final UserGroupRepository userGroupRepository;
  private final UserRepository userRepository;

  /** 头像上限 5MB：与通用文件上传区分，避免头像走 100MB 默认 cap */
  private static final long AVATAR_MAX_SIZE = 5L * 1024 * 1024;
  private static final Set<String> AVATAR_EXTENSIONS = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp");

  public FileInfo upload(MultipartFile file) {
    if (file == null) {
      BizException.throwException("请选择要上传的文件");
    }

    String originalName = file.getOriginalFilename();
    String relativePath = fileStorageService.store(file);

    String uid = UUID.randomUUID().toString();
    String url = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix()) + uid;
    FileRepositoryModel fileModel = new FileRepositoryModel()
        .setUid(uid)
        .setUserId(SecurityContext.getUserId())
        .setFileName(originalName)
        .setRelativePath(relativePath)
        .setFileSize(file.getSize())
        .setMimeType(file.getContentType())
        .setCreatedUserId(SecurityContext.getUserId())
        .setUpdatedUserId(SecurityContext.getUserId());
    fileRepository.add(fileModel.setSpaceId(SpaceContext.requireSpaceId()));

    return new FileInfo()
        .setFileUid(fileModel.getUid())
        .setUrl(url)
        .setFileName(originalName)
        .setFileSize(file.getSize())
        .setMimeType(file.getContentType());
  }

  /**
   * 头像上传（用户/机器人/空间/群组）：扩展名白名单 + 5MB 上限；定路径覆盖写盘（同归属重传直接覆盖，
   * 不堆孤儿文件），不写文件表（公开资料，不计入空间用量）。
   *
   * <p>
   * 归属与权限由后端推导：USER 取当前登录用户；BOT/SPACE 仅全局 admin；GROUP 须为该群 owner/admin。
   */
  public FileInfo uploadAvatar(MultipartFile file, String ownerType, String ownerUid) {
    if (file == null || file.isEmpty()) {
      BizException.throwException("请选择要上传的头像");
    }
    if (file.getSize() > AVATAR_MAX_SIZE) {
      BizException.throwException("头像文件大小不能超过5MB");
    }
    String originalFilename = file.getOriginalFilename();
    String ext = "";
    if (originalFilename != null && originalFilename.contains(".")) {
      ext = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase(Locale.ROOT);
    }
    if (!AVATAR_EXTENSIONS.contains(ext)) {
      BizException.throwException("仅支持 jpg、jpeg、png、gif、webp 格式的图片");
    }

    String ownerKey = resolveAvatarOwnerKey(ownerType, ownerUid);
    String relativePath = fileStorageService.storeAvatar(file, ownerKey);
    String url = FWPath.ensureTrailingSlash(fileConfig.getUrlPrefix())
        + relativePath.replace("\\", "/");
    return new FileInfo()
        .setUrl(url)
        .setFileName(originalFilename)
        .setFileSize(file.getSize())
        .setMimeType(file.getContentType());
  }

  private String resolveAvatarOwnerKey(String ownerType, String ownerUid) {
    if ("USER".equalsIgnoreCase(ownerType)) {
      // 个人头像只能改自己：归属 uid 取自登录态，忽略入参
      return SecurityContext.getUserUid();
    }
    if ("BOT".equalsIgnoreCase(ownerType)) {
      SecurityContext.requireAdmin();
      UserRepositoryModel bot = userRepository
          .getUserByAccount(HalloConstants.SYSTEM_BOT_ACCOUNT);
      if (bot == null || FWString.isNullOrEmpty(bot.getUid())) {
        BizException.throwException("聊天机器人未初始化");
      }
      return bot.getUid();
    }
    if (FWString.isNullOrEmpty(ownerUid)) {
      BizException.throwException("头像归属不能为空");
    }
    if ("SPACE".equalsIgnoreCase(ownerType)) {
      SecurityContext.requireAdmin();
      SpaceRepositoryModel space = spaceRepository.getSpace(ownerUid.trim());
      if (space == null || space.getId() == null) {
        BizException.throwException("空间不存在:{}", ownerUid);
      }
      return space.getUid();
    }
    if ("GROUP".equalsIgnoreCase(ownerType)) {
      GroupRepositoryParam param = new GroupRepositoryParam();
      param.setUid(ownerUid.trim());
      List<GroupRepositoryModel> groups = groupRepository.getGroupList(param);
      if (groups.size() != 1) {
        BizException.throwException("群组不存在:{}", ownerUid);
      }
      GroupRepositoryModel group = groups.get(0);
      UserGroupRepositoryParam relParam = new UserGroupRepositoryParam();
      relParam.setUserId(SecurityContext.getUserId());
      relParam.setGroupId(group.getId());
      GroupRoleType role = userGroupRepository.getUserGroupList(relParam).stream()
          .findFirst().map(UserGroupRepositoryModel::getRole).orElse(null);
      if (role != GroupRoleType.OWNER && role != GroupRoleType.ADMIN
          && !SecurityContext.isAdmin()) {
        BizException.throwException("无权更换该群头像");
      }
      return group.getUid();
    }
    return BizException.throwException("未知头像归属:{}", ownerType);
  }
}
