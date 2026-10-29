package com.hallo.api.components.file;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.hallo.fw.config.system.FileConfig;
import com.hallo.fw.context.SpaceContext;
import com.hallo.fw.exception.BizException;
import com.hallo.fw.io.FWFile;
import com.hallo.fw.util.FWLogUtil;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class LocalFileStorageService {

  private final FileConfig fileConfig;

  /**
   * 普通文件落盘：路径 {@code {uploadDir}/files/{spaceUid}/{uuid前两位}/{uuid}}，按 uuid 分片散列。
   *
   * <p>
   * 不保留原始扩展名：Content-Type 取自落表记录的 mimeType，下载文件名取自记录里的原始名，磁盘后缀用不上。
   * 头像相反：{@link #storeAvatar} 不落文件表，Content-Type 只能靠后缀反推。
   */
  public String store(MultipartFile file) {
    // 只校验文件大小，不校验文件类型（任意类型均可上传）
    checkSize(file);

    String uuid = UUID.randomUUID().toString();
    String relativePath = "files/" + SpaceContext.requireSpaceUid() + "/" + uuid.substring(0, 2) + "/" + uuid;
    saveBytes(file, relativePath);
    return relativePath;
  }

  public String storeAvatar(MultipartFile file, String userUid) {
    // 头像文件大小校验由 UserService 完成，这里只做兜底
    checkSize(file);

    String originalName = file.getOriginalFilename();
    String ext = "";
    if (originalName != null && originalName.contains(".")) {
      ext = originalName.substring(originalName.lastIndexOf(".")).toLowerCase(Locale.ROOT);
    }

    // 头像路径: {uploadDir}/avatars/{用户uid}.{ext}（跨空间共用）
    String relativePath = "avatars/" + userUid + ext;

    // 扩展名变化时旧路径成孤儿：写盘前清掉该用户的旧头像
    Path oldAvatar = resolveAvatarPath(userUid);
    if (oldAvatar != null) {
      try {
        Files.deleteIfExists(oldAvatar);
      } catch (IOException e) {
        FWLogUtil.error(String.format("旧头像清理失败: %s", oldAvatar));
        FWLogUtil.error(e);
      }
    }

    saveBytes(file, relativePath);
    return relativePath;
  }

  public Path resolvePath(String relativePath) {
    Path fullPath = Paths.get(fileConfig.getUploadDir(), relativePath).normalize();
    if (!fullPath.startsWith(Paths.get(fileConfig.getUploadDir()).normalize())) {
      return null;
    }
    return fullPath;
  }

  /** 删除物理文件（彻底删除节点、覆盖旧版本时清理） */
  public void delete(String relativePath) {
    if (relativePath == null || relativePath.isBlank()) {
      return;
    }
    Path fullPath = resolvePath(relativePath);
    if (fullPath == null) {
      return;
    }
    try {
      Files.deleteIfExists(fullPath);
    } catch (IOException e) {
      FWLogUtil.error(String.format("文件删除失败: %s", fullPath));
      FWLogUtil.error(e);
    }
  }

  public Path resolveAvatarPath(String userUid) {
    if (userUid == null || userUid.isEmpty()) {
      return null;
    }
    Path avatarDir = Paths.get(fileConfig.getUploadDir(), "avatars");
    if (!Files.isDirectory(avatarDir)) {
      return null;
    }
    // 请求路径是 /file/avatars/{userUid}.{ext}，路径变量会连扩展名一起捕获，
    // 故入参可带可不带扩展名：先按完整文件名精确匹配，再按前缀匹配（不带扩展名的请求）。
    // 不用 DirectoryStream glob，避免 userUid 里的通配符匹配到他人头像
    try (DirectoryStream<Path> stream = Files.newDirectoryStream(avatarDir)) {
      for (Path path : stream) {
        String name = path.getFileName().toString();
        if (Files.isRegularFile(path) && (name.equals(userUid) || name.startsWith(userUid + "."))) {
          return resolvePath("avatars/" + name);
        }
      }
    } catch (IOException e) {
      FWLogUtil.error(e);
    }
    return null;
  }

  /** 大小兜底校验 */
  private void checkSize(MultipartFile file) {
    if (file.getSize() > fileConfig.getMaxSize()) {
      throw new BizException("文件大小超过限制: " + (fileConfig.getMaxSize() / 1024 / 1024) + "MB");
    }
  }

  /** 纯写盘 */
  private void saveBytes(MultipartFile file, String relativePath) {
    String fullPath = Paths.get(fileConfig.getUploadDir(), relativePath).toString();
    try {
      FWFile.save(fullPath, file.getBytes());
    } catch (Exception e) {
      FWLogUtil.error(String.format("文件保存失败: %s", fullPath));
      FWLogUtil.error(e);
      throw new BizException("文件保存失败");
    }
  }

}
