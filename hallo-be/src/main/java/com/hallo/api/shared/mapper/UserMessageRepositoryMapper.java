package com.hallo.api.shared.mapper;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.shared.mapper.model.MessageRepositoryModel;
import com.hallo.api.shared.mapper.parameter.MessageRepositoryParam;

/**
 * @author zhouzhichao
 */
@Mapper
public interface UserMessageRepositoryMapper {
  void add(MessageRepositoryModel m);

  int update(MessageRepositoryParam parameter);
}
