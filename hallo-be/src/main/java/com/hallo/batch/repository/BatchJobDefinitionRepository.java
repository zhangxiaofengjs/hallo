package com.hallo.batch.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.batch.mapper.BatchJobDefinitionMapper;
import com.hallo.batch.mapper.model.BatchJobDefinitionModel;
import com.hallo.batch.mapper.parameter.BatchJobDefinitionParam;

import lombok.RequiredArgsConstructor;

/**
 * 批处理作业定义仓储
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Repository
@RequiredArgsConstructor
public class BatchJobDefinitionRepository {
  private final BatchJobDefinitionMapper batchJobDefinitionMapper;

  public List<BatchJobDefinitionModel> getList(BatchJobDefinitionParam param) {
    return batchJobDefinitionMapper.getList(param);
  }

  public void add(BatchJobDefinitionModel model) {
    batchJobDefinitionMapper.add(model);
  }

  public int update(BatchJobDefinitionModel model) {
    return batchJobDefinitionMapper.update(model);
  }
}
