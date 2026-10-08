package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.shared.mapper.model.VoiceCallRepositoryModel;
import com.hallo.api.shared.mapper.parameter.VoiceCallRepositoryParam;

/**
 * 语音通话记录 Mapper
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Mapper
public interface VoiceCallRepositoryMapper {
  /**
   * 动态条件查询通话记录。
   */
  List<VoiceCallRepositoryModel> getList(VoiceCallRepositoryParam param);

  /** 插入通话记录，回填自增主键 */
  int add(VoiceCallRepositoryModel model);

  /**
   * 更新通话记录，按 uid 更新可变字段。
   */
  int update(VoiceCallRepositoryModel model);

}
