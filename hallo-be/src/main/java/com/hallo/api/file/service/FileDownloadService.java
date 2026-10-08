package com.hallo.api.file.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;

import com.hallo.api.components.file.LocalFileStorageService;
import com.hallo.api.components.space.SpaceCache;
import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.repository.FileRepository;
import com.hallo.fw.context.SecurityContext;

import jakarta.servlet.http.HttpServletRequest;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;

/**
 * 文件下载：查记录 + 空间成员校验 + 内容类型判定 + 发字节（磁盘路径解析委托
 * {@link LocalFileStorageService}）。
 *
 * <p>
 * 解析失败（无记录、路径越界、非空间成员）一律 404 —— uid 不可构造，不区分失败原因防探测。
 */
@Service
@RequiredArgsConstructor
public class FileDownloadService {

  private final FileRepository fileRepository;
  private final SpaceCache spaceCache;
  private final LocalFileStorageService fileStorageService;

  /**
   * 普通文件下载：{@code /file/{uid}}，uid 全局唯一且不可构造。
   * 落表记录（含历史头像记录）要求请求者是文件所在空间的成员。
   */
  public ResponseEntity<?> serveFile(String fileUid, HttpServletRequest request) {
    if (fileUid == null || fileUid.isEmpty() || fileUid.contains("..")) {
      return ResponseEntity.notFound().build();
    }
    FileRepositoryModel record = fileRepository.getFile(fileUid);
    if (record == null) {
      return ResponseEntity.notFound().build();
    }
    if (!spaceCache.hasMembership(SecurityContext.getUserUid(), record.getSpaceId())) {
      return ResponseEntity.notFound().build();
    }
    Path fullPath = fileStorageService.resolvePath(record.getRelativePath());
    if (fullPath == null) {
      return ResponseEntity.notFound().build();
    }
    return serve(new FileDownload(fullPath, parseMediaType(record.getMimeType()), record.getFileName()), request);
  }

  /**
   * 头像下载：固定路径 {@code /file/avatars/{userUid}.{ext}}（用户跨空间共用一个头像），
   * 不落文件表，登录即可访问（公开资料）。Content-Type 按扩展名识别。
   */
  public ResponseEntity<?> serveAvatar(String userUid, HttpServletRequest request) {
    if (userUid == null || userUid.isEmpty() || userUid.contains("..")) {
      return ResponseEntity.notFound().build();
    }
    Path fullPath = fileStorageService.resolveAvatarPath(userUid);
    if (fullPath == null) {
      return ResponseEntity.notFound().build();
    }
    MediaType contentType = MediaTypeFactory.getMediaType(fullPath.getFileName().toString())
        .orElse(MediaType.APPLICATION_OCTET_STREAM);
    return serve(new FileDownload(fullPath, contentType, userUid), request);
  }

  /** 组装响应头并发字节：支持单区间 Range（206），inline/attachment 按类型分 */
  private ResponseEntity<?> serve(FileDownload file, HttpServletRequest request) {
    Path fullPath = file.getPath();
    FileSystemResource resource = new FileSystemResource(fullPath);
    if (!resource.exists() || !resource.isReadable()) {
      return ResponseEntity.notFound().build();
    }

    MediaType contentType = file.getContentType();
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(contentType);
    headers.set("X-Content-Type-Options", "nosniff");
    headers.setCacheControl(CacheControl.noCache().cachePublic());
    headers.set(HttpHeaders.ACCEPT_RANGES, "bytes");
    if (inlineViewable(contentType)) {
      headers.setContentDisposition(ContentDisposition.inline().build());
    } else {
      headers.setContentDisposition(
          ContentDisposition.attachment().filename(file.getFileName(), StandardCharsets.UTF_8).build());
    }

    try {
      long length = resource.contentLength();
      String rangeHeader = request.getHeader(HttpHeaders.RANGE);
      if (rangeHeader != null) {
        List<HttpRange> ranges = HttpRange.parseRanges(rangeHeader);
        // 只支持单区间（视频拖动进度条只发单区间）；多区间请求回退为整文件 200
        if (ranges.size() == 1) {
          HttpRange range = ranges.get(0);
          long start = range.getRangeStart(length);
          long end = range.getRangeEnd(length);
          headers.set(HttpHeaders.CONTENT_RANGE, "bytes " + start + "-" + end + "/" + length);
          return ResponseEntity.status(HttpStatus.PARTIAL_CONTENT)
              .headers(headers)
              .contentLength(end - start + 1)
              .body(new InputStreamResource(
                  new BoundedInputStream(java.nio.file.Files.newInputStream(fullPath), start,
                      end - start + 1)));
        }
      }
      headers.setContentLength(length);
      return ResponseEntity.ok().headers(headers).body(resource);
    } catch (Exception e) {
      return ResponseEntity.notFound().build();
    }
  }

  private static MediaType parseMediaType(String mimeType) {
    try {
      return MediaType.parseMediaType(mimeType);
    } catch (Exception e) {
      return MediaType.APPLICATION_OCTET_STREAM;
    }
  }

  /** 仅光栅图片与音视频允许 inline：svg 等可执行类型一律 attachment，防存储型 XSS */
  private static boolean inlineViewable(MediaType contentType) {
    String type = contentType.getType();
    String subtype = contentType.getSubtype();
    if ("video".equals(type) || "audio".equals(type)) {
      return true;
    }
    return "image".equals(type)
        && ("png".equals(subtype) || "jpeg".equals(subtype) || "gif".equals(subtype)
            || "webp".equals(subtype) || "bmp".equals(subtype) || "avif".equals(subtype));
  }

  /** 解析完成、可下发的文件：磁盘路径 + 内容类型 + 下载文件名 */
  @Data
  @AllArgsConstructor
  private static class FileDownload {
    private Path path;
    private MediaType contentType;
    private String fileName;
  }

  /** 跳过前 start 字节、最多读 max 字节的流：给 206 分片用，避免把大视频全读进内存 */
  private static final class BoundedInputStream extends java.io.FilterInputStream {
    private long remaining;

    BoundedInputStream(java.io.InputStream in, long skip, long max) throws java.io.IOException {
      super(in);
      long skipped = 0;
      while (skipped < skip) {
        long n = in.skip(skip - skipped);
        if (n <= 0) {
          break;
        }
        skipped += n;
      }
      this.remaining = max;
    }

    @Override
    public int read() throws java.io.IOException {
      if (remaining <= 0) {
        return -1;
      }
      int b = super.read();
      if (b >= 0) {
        remaining--;
      }
      return b;
    }

    @Override
    public int read(byte[] buf, int off, int len) throws java.io.IOException {
      if (remaining <= 0) {
        return -1;
      }
      int n = super.read(buf, off, (int) Math.min(len, remaining));
      if (n > 0) {
        remaining -= n;
      }
      return n;
    }
  }
}
