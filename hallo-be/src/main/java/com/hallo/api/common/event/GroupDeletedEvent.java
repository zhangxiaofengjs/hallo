package com.hallo.api.common.event;

/**
 * 群被删除事件。
 *
 * <p>其它业务层（如计划任务）据此清掉指向该群的数据。同步事件：监听方与删群在同一线程、同一事务里，
 * 失败会被监听方自己吞掉，不影响删群。
 *
 * @author zhangxiaofeng
 * @create 2026年10月19日
 */
public record GroupDeletedEvent(Long groupId) {
}
