package com.hallo.batch.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Mapper;

import com.hallo.batch.mapper.model.BatchJobDefinitionModel;
import com.hallo.batch.mapper.parameter.BatchJobDefinitionParam;

/**
 * 批处理作业定义 Mapper
 *
 * @author zhangxiaofeng
 * @create 2026年10月15日
 */
@Mapper
public interface BatchJobDefinitionMapper {
  /** 动态条件查询作业定义 */
  List<BatchJobDefinitionModel> getList(BatchJobDefinitionParam param);

  /** 插入作业定义，回填自增主键 */
  int add(BatchJobDefinitionModel model);

  /** 按 id 更新作业定义 */
  int update(BatchJobDefinitionModel model);
}
