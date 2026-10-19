import type { HttpResponse } from '@/types'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

/** 上次执行结果 */
export interface BatchJobExecutionInfo {
  status: string
  resultMessage: string | null
  errorMessage: string | null
  startTime: string | null
  endTime: string | null
  durationMs: number | null
  triggeredBy: string | null
}

/** 后台计划任务 */
export interface BatchJobAdminResponse {
  id: number | null
  jobName: string
  jobGroup: string
  jobClass: string | null
  description: string | null
  cronExpression: string | null
  source: 'DEFINITION' | 'DYNAMIC'
  status: string
  enabled: boolean
  registered: boolean
  nextFireTime: string | null
  lastExecution: BatchJobExecutionInfo | null
}

class SystemBatchService {
  /** 任务列表（定义表任务 + 调度器中动态加入的任务） */
  listJobs = async (includeUserTask = false): Promise<BatchJobAdminResponse[]> => {
    const response = await httpService.get<HttpResponse<BatchJobAdminResponse[]>>(
      '/system/batch/job/list',
      { params: { includeUserTask } }
    )
    if (!response.success) return BizError.error(response.message)
    return response.data
  }

  /** 启用/停用任务 */
  setEnabled = async (jobName: string, jobGroup: string, enabled: boolean): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/system/batch/job/enabled', {
      jobName,
      jobGroup,
      enabled,
    })
    if (!response.success) return BizError.error(response.message)
  }

  /** 更新任务 Cron 表达式（留空表示仅手动触发） */
  updateCron = async (jobName: string, jobGroup: string, cronExpression: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/system/batch/job/cron', {
      jobName,
      jobGroup,
      cronExpression,
    })
    if (!response.success) return BizError.error(response.message)
  }

  /** 手动触发任务执行 */
  triggerNow = async (jobName: string, jobGroup: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>('/system/batch/job/trigger', {
      jobName,
      jobGroup,
    })
    if (!response.success) return BizError.error(response.message)
  }
}

export default new SystemBatchService()
