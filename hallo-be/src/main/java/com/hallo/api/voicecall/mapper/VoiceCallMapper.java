package com.hallo.api.voicecall.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.voicecall.mapper.model.VoiceCallModel;
import com.hallo.api.voicecall.mapper.parameter.VoiceCallParameter;

/**
 * 语音通话记录 Mapper
 *
 * @author zhangxiaofeng
 * @create 2026年08月20日
 */
@Mapper
public interface VoiceCallMapper {

  /** 插入通话记录，回填自增主键 */
  int add(VoiceCallModel model);

  /**
   * 动态条件查询通话记录。
   */
  List<VoiceCallModel> getList(VoiceCallParameter param);

  /**
   * 更新通话记录，按 uid 更新可变字段。
   */
  int update(VoiceCallModel model);

}
