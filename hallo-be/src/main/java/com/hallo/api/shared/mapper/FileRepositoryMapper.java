package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.parameter.FileRepositoryParam;

/**
 * @author shenshijia
 * @date 2026/07/17
 */
@Mapper
public interface FileRepositoryMapper {

  List<FileRepositoryModel> getList(FileRepositoryParam parameter);

  int add(FileRepositoryModel file);

  int delete(@Param("id") Long id, @Param("spaceId") Long spaceId);
}