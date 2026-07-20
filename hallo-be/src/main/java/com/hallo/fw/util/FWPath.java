package com.hallo.fw.util;

import java.io.File;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * 路径与文件名工具
 *
 * @author shenshijia
 * @date 2026/07/17
 */
public class FWPath {

    // ==================== 通用路径处理 ====================

    /**
     * 确保路径以 "/" 结尾
     * <p>
     * "/file" → "/file/"
     * "/file/" → "/file/"
     */
    public static String ensureTrailingSlash(String path) {
        if (FWString.isNullOrEmpty(path)) {
            return "/";
        }
        return path.endsWith("/") ? path : path + "/";
    }

    /**
     * 从路径中剥离指定前缀
     * <p>
     * "/file/2024/abc.pdf", "/file/" → "2024/abc.pdf"
     */
    public static String stripPrefix(String path, String prefix) {
        if (FWString.isNullOrEmpty(path) || FWString.isNullOrEmpty(prefix)) {
            return path;
        }
        if (path.startsWith(prefix)) {
            return path.substring(prefix.length());
        }
        return path;
    }

    // ==================== URL/资源映射 ====================

    /**
     * 将 URL 前缀转换为 Spring 资源映射模式
     * <p>
     * "/file/"  → "/file/**"
     * "/file"   → "/file/**"
     */
    public static String toResourcePattern(String urlPrefix) {
        if (FWString.isNullOrEmpty(urlPrefix)) {
            return "/**";
        }
        String trimmed = urlPrefix.endsWith("/")
            ? urlPrefix.substring(0, urlPrefix.length() - 1)
            : urlPrefix;
        return trimmed + "/**";
    }

    /**
     * 将文件系统路径转换为 Spring 资源定位 URI（末尾保证带 "/"）
     * <p>
     * "c:/hallo/files" → "file:///c:/hallo/files/"
     */
    public static String toResourceLocation(String dirPath) {
        return ensureTrailingSlash(Paths.get(dirPath).toUri().toString());
    }

    // ==================== 临时文件名 ====================

    /**
     * 随机临时文件名
     */
    public static String getTempFileName() {
        return getTempFileName(null);
    }

    /**
     * 带后缀的随机临时文件名
     */
    public static String getTempFileName(String suffix) {
        String tempName = UUID.randomUUID().toString();
        if (suffix != null) {
            tempName += suffix;
        }
        return tempName;
    }

    // ==================== 扩展名 ====================

    /**
     * 去除文件名扩展名
     * <p>
     * "hello.txt" → "hello"
     * ".gitignore" → ""
     * "noext" → "noext"
     */
    public static String cutExtension(String fileName) {
        int index = fileName.lastIndexOf('.');
        if (index == -1) {
            return fileName;
        }
        return fileName.substring(0, index);
    }

    /**
     * 获取扩展名（带点）
     * <p>
     * "hello.txt" → ".txt"
     */
    public static String getExtension(String fileName) {
        return getExtension(fileName, true);
    }

    /**
     * 获取扩展名
     * <p>
     * withDot=true:  "hello.txt" → ".txt"
     * withDot=false: "hello.txt" → "txt"
     */
    public static String getExtension(String fileName, boolean withDot) {
        int index = fileName.lastIndexOf('.');
        if (index == -1) {
            return "";
        }
        return fileName.substring(withDot ? index : index + 1);
    }

    // ==================== 目录 ====================

    /**
     * 获取文件路径所在的父目录
     * <p>
     * "c:/hallo/files/abc.txt" → "c:\hallo\files"
     */
    public static String getDirectory(String filePath) {
        File file = new File(filePath);
        return file.getParent();
    }
}