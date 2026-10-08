// 空间内角色（对应后端 SpaceService 的 ROLE_*，落库为 t_user_space.c_role）
export enum SpaceRoleEnum {
  MEMBER = 0, // 普通成员
  ADMIN = 1, // 管理员
  OWNER = 2, // 空间所有者
}
