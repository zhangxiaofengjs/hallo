package com.hallo.api.webhook.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.webhook.mapper.model.WebhookEventModel;
import com.hallo.api.webhook.mapper.parameter.WebhookEventParameter;

/**
 * webhook 接收事件 Mapper
 *
 * @author zhangxiaofeng
 */
@Mapper
public interface WebhookEventMapper {

  /**
   * 插入事件；冲突（event_id 已存在）时忽略并返回 null
   *
   * @return 新插入行 id；重复事件返回 null
   */
  Long insert(WebhookEventModel record);

  /**
   * 按条件查询单条事件；）
   */
  List<WebhookEventModel> getList(WebhookEventParameter param);

  /**
   * 整行更新（先 get 出完整记录再改字段）；必填 id、updater
   */
  int update(WebhookEventModel record);
}
