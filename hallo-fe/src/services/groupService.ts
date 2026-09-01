import type { HttpResponse } from '@/types'
import type { Announcement, AnnouncementReadStatus } from '@/types/announcement'
import type { User } from '@/types/user'
import BizError from '@/utils/bizErrorUtil'
import httpService from '@/utils/httpUtil'

class GroupService {
  /**
   * 添加群组
   */
  addGroup = async (name: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/group`, {
      name,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 添加用户到群组
   */
  addUsersToGroup = async (groupUid: string, userUids: string[]): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(`/group/${groupUid}/users`, {
      userUids,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 查询群组成员
   */
  getGroupUsers = async (groupUid: string): Promise<User[]> => {
    const response = await httpService.get<HttpResponse<User[]>>(`/group/${groupUid}/users`)
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 从群组移除成员
   */
  removeGroupUser = async (groupUid: string, userUid: string): Promise<boolean> => {
    const response = await httpService.delete<HttpResponse<boolean>>(
      `/group/${groupUid}/users/${userUid}`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 更新群组信息
   */
  updateGroup = async (
    groupUid: string,
    data: { name?: string; avatar?: string }
  ): Promise<void> => {
    const response = await httpService.put<HttpResponse<null>>(`/group/${groupUid}`, data)
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 设置群管理员
   */
  setGroupAdmins = async (groupUid: string, userUids: string[]): Promise<void> => {
    const response = await httpService.put<HttpResponse<null>>(`/group/${groupUid}/admins`, {
      userUids,
    })
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 转让群主
   */
  transferGroupOwner = async (groupUid: string, userUid: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/transfer-owner`,
      {
        userUid,
      }
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 查询群公告列表
   */
  getAnnouncements = async (groupUid: string): Promise<Announcement[]> => {
    const response = await httpService.get<HttpResponse<Announcement[]>>(
      `/group/${groupUid}/announcements`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 查询未读群公告列表
   */
  getUnreadAnnouncements = async (groupUid: string): Promise<Announcement[]> => {
    const response = await httpService.get<HttpResponse<Announcement[]>>(
      `/group/${groupUid}/announcements/unread`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 新建群公告
   */
  createAnnouncement = async (groupUid: string, content: string): Promise<Announcement> => {
    const response = await httpService.post<HttpResponse<Announcement>>(
      `/group/${groupUid}/announcements`,
      {
        content,
      }
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }

  /**
   * 编辑群公告
   */
  updateAnnouncement = async (
    groupUid: string,
    announcementId: number,
    content: string
  ): Promise<void> => {
    const response = await httpService.put<HttpResponse<null>>(
      `/group/${groupUid}/announcements/${announcementId}`,
      {
        content,
      }
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 删除群公告
   */
  deleteAnnouncement = async (groupUid: string, announcementId: number): Promise<void> => {
    const response = await httpService.delete<HttpResponse<null>>(
      `/group/${groupUid}/announcements/${announcementId}`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 标记单条群公告已读
   */
  markAnnouncementAsRead = async (groupUid: string, announcementId: number): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/announcements/${announcementId}/read`,
      {}
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 全部群公告标记已读
   */
  markAllAnnouncementsAsRead = async (groupUid: string): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/announcements/read`,
      {}
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 置顶/取消置顶群公告
   */
  togglePinAnnouncement = async (groupUid: string, announcementId: number): Promise<void> => {
    const response = await httpService.post<HttpResponse<null>>(
      `/group/${groupUid}/announcements/${announcementId}/pin`,
      {}
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
  }

  /**
   * 查询群公告已读状态明细
   */
  getAnnouncementReadStatus = async (
    groupUid: string,
    announcementId: number
  ): Promise<AnnouncementReadStatus> => {
    const response = await httpService.get<HttpResponse<AnnouncementReadStatus>>(
      `/group/${groupUid}/announcements/${announcementId}/read-status`
    )
    if (!response.success) {
      return BizError.error(response.message)
    }
    return response.data
  }
}

export default new GroupService()
