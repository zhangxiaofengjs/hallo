package com.hallo.api.webhook.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.webhook.mapper.model.WebhookTokenModel;
import com.hallo.api.webhook.mapper.parameter.WebhookTokenParameter;

/**
 * webhook 令牌 Mapper
 *
 * @author zhangxiaofeng
 */
@Mapper
public interface WebhookTokenMapper {

  /**
   * 签发令牌
   */
  Long insert(WebhookTokenModel record);

  /** 令牌查询（唯一 get）：动态条件按 id / caller / tokenHash / creator 过滤 */
  List<WebhookTokenModel> getList(WebhookTokenParameter parameter);

  /** 更新最近使用时间（校验通过后） */
  int update(WebhookTokenModel record);

  /** 吊销（物理删除） */
  int delete(Long id);
}
