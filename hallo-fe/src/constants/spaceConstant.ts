import { SpaceRoleEnum } from '@/enums/spaceEnum'

export const SPACE_ROLE_LIST = [
  { label: '成员', value: SpaceRoleEnum.MEMBER },
  { label: '管理员', value: SpaceRoleEnum.ADMIN },
  { label: '拥有者', value: SpaceRoleEnum.OWNER },
]

export const SPACE_ROLE_MAP: Record<SpaceRoleEnum, string> = {
  [SpaceRoleEnum.MEMBER]: '成员',
  [SpaceRoleEnum.ADMIN]: '管理员',
  [SpaceRoleEnum.OWNER]: '拥有者',
}
