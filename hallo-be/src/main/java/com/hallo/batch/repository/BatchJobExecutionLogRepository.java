package com.hallo.batch.repository;

import java.util.List;

import org.springframework.stereotype.Repository;

import com.hallo.batch.mapper.BatchJobExecutionLogMapper;
import com.hallo.batch.mapper.model.BatchJobExecutionLogModel;
import com.hallo.batch.mapper.parameter.BatchJobExecutionLogParam;

import lombok.RequiredArgsConstructor;

/**
 * 批处理作业执行日志仓储
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Repository
@RequiredArgsConstructor
public class BatchJobExecutionLogRepository {
  private final BatchJobExecutionLogMapper batchJobExecutionLogMapper;

  public List<BatchJobExecutionLogModel> getList(BatchJobExecutionLogParam param) {
    return batchJobExecutionLogMapper.getList(param);
  }

  public void add(BatchJobExecutionLogModel model) {
    batchJobExecutionLogMapper.add(model);
  }

  public int update(BatchJobExecutionLogModel model) {
    return batchJobExecutionLogMapper.update(model);
  }
}
