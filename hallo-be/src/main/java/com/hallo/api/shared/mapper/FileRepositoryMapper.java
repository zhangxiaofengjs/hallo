package com.hallo.api.shared.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.api.shared.mapper.model.FileRepositoryModel;
import com.hallo.api.shared.mapper.parameter.FileRepositoryParam;

/**
 * @author shenshijia
 * @date 2026/07/17
 */
@Mapper
public interface FileRepositoryMapper {

    List<FileRepositoryModel> getFileList(FileRepositoryParam parameter);

    int add(FileRepositoryModel file);

    int delete(Long id);
}