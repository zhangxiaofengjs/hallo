package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.DocumentNodeRepositoryModel;
import com.hallo.api.shared.mapper.parameter.DocumentNodeRepositoryParam;

/**
 * 文档节点数据访问。
 */
@Mapper
public interface DocumentNodeRepositoryMapper {

  List<DocumentNodeRepositoryModel> getList(DocumentNodeRepositoryParam param);

  int add(DocumentNodeRepositoryModel model);

  int update(DocumentNodeRepositoryModel model);

  int delete(@Param("ids") List<Long> ids);
}
