package com.hallo.fw.config.websocket;

/**
 * {@link WebSocketMessageTemplate#sendUser} 的空间投递范围。
 *
 * <p>
 * 同一账号可能同时开在多个空间下，每个端只应收到与自己所在空间匹配的消息，
 * 故投递前要按「端所在空间」过滤。
 */
public enum SpaceTarget {
  /** 只发停在该消息所属空间（{@code SpaceContext}）的端 */
  CURRENT,
  /** 只发停在其它的空间的端：跨空间未读角标旁路 */
  OTHER,
  /** 全部端，不按空间过滤：空间名称/图标这类跨空间元数据 */
  ALL
}
