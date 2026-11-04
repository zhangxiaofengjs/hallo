package com.hallo.api.shared.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.api.shared.mapper.UserFriendRepositoryMapper;
import com.hallo.fw.context.SpaceContext;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class UserFriendRepository {
  private final UserFriendRepositoryMapper userFriendRepositoryMapper;

  /**
   * 添加好友关系
   *
   * @param userId
   * @param friendId
   */
  public void add(Long userId, Long friendId) {
    add(userId, friendId, SpaceContext.requireSpaceId());
  }

  /**
   * 添加好友关系（显式指定空间）：供注册等没有请求空间上下文的场景使用。
   *
   * @param userId   用户ID
   * @param friendId 好友ID
   * @param spaceId  所属空间ID
   */
  public void add(Long userId, Long friendId, Long spaceId) {
    userFriendRepositoryMapper.add(userId, friendId, spaceId);
  }

  /**
   * 删除好友关系
   *
   * @param userId
   * @param friendId
   */
  public void delete(Long userId, Long friendId) {
    userFriendRepositoryMapper.delete(userId, friendId, SpaceContext.requireSpaceId());
  }

  /**
   * 删除用户的所有好友关系（双向）
   *
   * @param userId
   */
  public void deleteAllByUser(Long userId) {
    userFriendRepositoryMapper.deleteAllByUser(userId, SpaceContext.requireSpaceId());
  }

  /**
   * 查询用户的好友 UID 列表
   *
   * @param userId
   * @return
   */
  public List<String> getFriendUids(Long userId) {
    return userFriendRepositoryMapper.getFriendUids(userId, SpaceContext.requireSpaceId());
  }
}
