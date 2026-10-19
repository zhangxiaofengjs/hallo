package com.hallo.batch.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.batch.mapper.model.BatchJobExecutionLogModel;
import com.hallo.batch.mapper.parameter.BatchJobExecutionLogParam;

/**
 * 批处理作业执行日志 Mapper
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Mapper
public interface BatchJobExecutionLogMapper {
  /** 动态条件查询执行日志，每个作业（作业名 + 分组）只取最近一次 */
  List<BatchJobExecutionLogModel> getList(BatchJobExecutionLogParam param);

  /** 插入执行日志，回填自增主键 */
  int add(BatchJobExecutionLogModel model);

  /** 按 id 更新执行日志 */
  int update(BatchJobExecutionLogModel model);
}
