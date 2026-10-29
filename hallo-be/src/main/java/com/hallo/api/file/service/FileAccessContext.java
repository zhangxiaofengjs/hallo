package com.hallo.api.file.service;

/**
 * 一次文件库访问判定所需的身份信息。
 * TODO 权限未仔细做 二期再说
 *
 * @param userId      当前用户ID
 * @param globalAdmin 是否全局管理员
 * @param spaceAdmin  是否当前空间的管理员/拥有者
 */
public record FileAccessContext(Long userId, boolean globalAdmin, boolean spaceAdmin) {
}
