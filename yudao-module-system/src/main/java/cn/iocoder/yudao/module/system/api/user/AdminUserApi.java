package cn.iocoder.yudao.module.system.api.user;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Admin 用户 API 接口
 *
 * @author 芋道源码
 */
public interface AdminUserApi {

    /**
     * 查询用户
     *
     * @param id 用户编号
     * @return 用户
     */
    AdminUserRespDTO getUser(Long id);

    /**
     * 按手机号查询用户
     *
     * @param mobile 手机号
     * @return 用户
     */
    AdminUserRespDTO getUserByMobile(String mobile);

    /**
     * 查询用户的下属用户列表
     *
     * @param id 用户编号
     * @return 下属用户列表，不包含自己
     */
    List<AdminUserRespDTO> getUserListBySubordinate(Long id);

    /**
     * 按编号查询用户列表
     *
     * @param ids 用户编号数组
     * @return 用户列表
     */
    List<AdminUserRespDTO> getUserList(Collection<Long> ids);

    /**
     * 查询指定部门的用户列表
     *
     * @param deptIds 部门编号数组
     * @return 用户列表
     */
    List<AdminUserRespDTO> getUserListByDeptIds(Collection<Long> deptIds);

    /**
     * 查询指定岗位的用户列表
     *
     * @param postIds 岗位编号数组
     * @return 用户列表
     */
    List<AdminUserRespDTO> getUserListByPostIds(Collection<Long> postIds);

    /**
     * 按昵称模糊查询用户列表
     *
     * @param nickname 昵称关键词
     * @return 用户列表
     */
    List<AdminUserRespDTO> getUserListByNickname(String nickname);

    /**
     * 查询指定状态的用户列表
     *
     * @param status 用户状态
     * @return 用户列表
     */
    List<AdminUserRespDTO> getUserListByStatus(Integer status);

    /**
     * 查询指定编号的用户 Map
     *
     * @param ids 用户编号数组
     * @return 用户 Map
     */
    default Map<Long, AdminUserRespDTO> getUserMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        List<AdminUserRespDTO> users = getUserList(ids);
        return CollectionUtils.convertMap(users, AdminUserRespDTO::getId);
    }

    /**
     * 校验用户是否有效。如下情况，视为无效：
     * 1. 用户编号不存在
     * 2. 用户被禁用
     *
     * @param id 用户编号
     * @return 校验通过的用户
     */
    AdminUserRespDTO validateUser(Long id);

    /**
     * 校验用户们是否有效。如下情况，视为无效：
     * 1. 用户编号不存在
     * 2. 用户被禁用
     *
     * @param ids 用户编号数组
     */
    void validateUserList(Collection<Long> ids);

}
