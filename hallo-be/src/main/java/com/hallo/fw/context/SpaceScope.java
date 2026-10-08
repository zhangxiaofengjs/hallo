package com.hallo.fw.context;

/**
 * 空间作用域：空间主键与对外 uid 的绑定值
 *
 * @author zhangxiaofeng
 */
public record SpaceScope(Long spaceId, String spaceUid) {

  /** 日志里直接拼对象即可：只打对外 uid，不刷主键 */
  @Override
  public String toString() {
    return spaceUid;
  }
}
