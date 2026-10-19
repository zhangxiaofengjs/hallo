import type { HttpResponse } from '@/types'
import type { ScheduledTask, ScheduledTaskForm } from '@/types/scheduledTask'
import BizError from '@/utils/bizErrorUtil'
import { clientTimeZone } from '@/utils/dateUtil'
import httpService from '@/utils/httpUtil'

class ScheduledTaskService {
  /**
   * 我的计划任务列表
   *
   * @param chatType  从哪个会话打开的：GROUP=群聊，USER=私聊；空则返回全部
   * @param targetUid 群聊时的群 uid（后端按它限定 c_target_id）
   */
  listTasks = async (
    chatType: string | null = null,
    targetUid: string | null = null
  ): Promise<ScheduledTask[]> => {
    const response = await httpService.get<HttpResponse<ScheduledTask[]>>(`/schedule/task/list`, {
      params: {
        ...(chatType ? { chatType } : {}),
        ...(targetUid ? { targetUid } : {}),
      },
    })
    if (!response.success) return BizError.error(response.message)
    return response.data
  }

  /**
   * 新增计划任务
   */
  addTask = async (form: ScheduledTaskForm): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/schedule/task/add`, form)
    if (!response.success) return BizError.error(response.message)
  }

  /**
   * 修改计划任务
   */
  updateTask = async (form: ScheduledTaskForm): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/schedule/task/update`, form)
    if (!response.success) return BizError.error(response.message)
  }

  /**
   * 删除计划任务
   */
  deleteTask = async (id: number): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/schedule/task/delete`, { id })
    if (!response.success) return BizError.error(response.message)
  }

  /**
   * 预览 Cron 表达式接下来的触发时间（由后端用调度器同一套引擎计算，按客户端时区）
   */
  previewCron = async (cronExpression: string, timeZone = clientTimeZone()): Promise<string[]> => {
    const response = await httpService.post<HttpResponse<string[]>>(`/schedule/cron/preview`, {
      cronExpression,
      timeZone,
    })
    if (!response.success) return BizError.error(response.message)
    return response.data
  }
}

export default new ScheduledTaskService()
