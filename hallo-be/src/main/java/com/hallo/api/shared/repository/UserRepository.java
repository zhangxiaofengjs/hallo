package com.hallo.api.shared.repository;

import com.hallo.fw.context.SecurityContext;
import com.hallo.fw.util.FWList;

import lombok.RequiredArgsConstructor;

import java.util.List;
import org.springframework.stereotype.Repository;

import com.hallo.api.common.enums.UserStatus;
import com.hallo.api.shared.mapper.UserRepositoryMapper;
import com.hallo.api.shared.mapper.model.UserRepositoryModel;
import com.hallo.api.shared.mapper.parameter.UserRepositoryParam;

@Repository
@RequiredArgsConstructor
public class UserRepository{
    private final UserRepositoryMapper userRepositoryMapper;

    public List<UserRepositoryModel> getUserList(UserRepositoryParam param){
        if (param == null) {
			param = new UserRepositoryParam();
		}
        List<UserRepositoryModel> userList = userRepositoryMapper.getUserList(param);
        return userList;
    }

    /**
   * 根据UID查询用户信息
   *
   * @param uid
   * @return
   */
    public UserRepositoryModel getUserByUid(String uid){
        UserRepositoryParam parameter = new UserRepositoryParam();
        parameter.setUid(uid);
        List<UserRepositoryModel> users = getUserList(parameter);
        if (users.size() == 1) {
            return users.get(0);
        }
        return null;
    }

    /**
   * 根据ID查询用户信息
   *
   * @param uid
   * @return
   */
    public UserRepositoryModel getUserById(Integer id) {
        UserRepositoryParam parameter = new UserRepositoryParam();
        parameter.setId(id);
        List<UserRepositoryModel> users = getUserList(parameter);
        if (users.size() == 1) {
            return users.get(0);
        }
        return null;
    }

    /**
     * 根据ID列表批量查询用户
     *
     * @param ids
     * @return
     */
    public List<UserRepositoryModel> getUserListByIds(List<Integer> ids) {
        if (FWList.isEmpty(ids)) {
            return FWList.create();
        }
        return userRepositoryMapper.getUserListByIds(ids);
    }

    public void add(UserRepositoryModel user) {
        userRepositoryMapper.add(user);
    }

    /**
   * 更新用户信息
   *
   * @param 用户对象
   */
    public void update(UserRepositoryModel user){
        userRepositoryMapper.update(user);
    }

    /**
   * 更新用户信息
   *
   * @param 用户对象
   */
    public void updateStatusById(Integer id, UserStatus status){
        UserRepositoryModel user = new UserRepositoryModel();
        user.setId(id);
        user.setStatus(status);
        user.setUpdatedUserId(SecurityContext.getLoginUserId());
        update(user);
    }

    public void updateAvatarById(Integer id, String avatar) {
        UserRepositoryModel user = new UserRepositoryModel();
        user.setId(id);
        user.setAvatar(avatar);
        user.setUpdatedUserId(SecurityContext.getLoginUserId());
        update(user);
    }

}