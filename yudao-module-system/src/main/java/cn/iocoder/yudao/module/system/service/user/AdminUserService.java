package cn.iocoder.yudao.module.system.service.user;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.module.system.controller.admin.auth.vo.AuthRegisterReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.profile.UserProfileUpdatePasswordReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.profile.UserProfileUpdateReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserImportExcelVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserImportRespVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserPageReqVO;
import cn.iocoder.yudao.module.system.controller.admin.user.vo.user.UserSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO;
import jakarta.validation.Valid;
import org.springframework.lang.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 后台用户 Service 接口
 *
 * @author 芋道源码
 */
public interface AdminUserService {

    /**
     * 新增用户
     *
     * @param createReqVO 用户信息
     * @return 用户编号
     */
    Long createUser(@Valid UserSaveReqVO createReqVO);

    /**
     * 注册用户
     *
     * @param registerReqVO 用户信息
     * @return 用户信息
     */
    AdminUserDO registerUser(@Valid AuthRegisterReqVO registerReqVO);

    /**
     * 更新用户
     *
     * @param updateReqVO 用户信息
     */
    void updateUser(@Valid UserSaveReqVO updateReqVO);

    /**
     * 更新用户的最后登录信息
     *
     * @param id 用户编号
     * @param loginIp 登录 IP
     */
    void updateUserLogin(Long id, String loginIp);

    /**
     * 更新用户个人信息
     *
     * @param id 用户编号
     * @param reqVO 用户个人信息
     */
    void updateUserProfile(Long id, @Valid UserProfileUpdateReqVO reqVO);

    /**
     * 更新用户个人密码
     *
     * @param id 用户编号
     * @param reqVO 旧密码和新密码
     */
    void updateUserPassword(Long id, @Valid UserProfileUpdatePasswordReqVO reqVO);

    /**
     * 更新用户密码
     *
     * @param id       用户编号
     * @param password 密码
     */
    void updateUserPassword(Long id, String password);

    /**
     * 更新用户状态
     *
     * @param id     用户编号
     * @param status 状态
     */
    void updateUserStatus(Long id, Integer status);

    /**
     * 删除用户
     *
     * @param id 用户编号
     */
    void deleteUser(Long id);

    /**
     * 批量删除用户
     *
     * @param ids 用户编号数组
     */
    void deleteUserList(List<Long> ids);

    /**
     * 按用户名查询用户
     *
     * @param username 用户名
     * @return 用户
     */
    AdminUserDO getUserByUsername(String username);

    /**
     * 按手机号查询用户
     *
     * @param mobile 手机号
     * @return 用户
     */
    AdminUserDO getUserByMobile(String mobile);

    /**
     * 查询用户分页
     *
     * @param reqVO 分页条件
     * @return 用户分页
     */
    PageResult<AdminUserDO> getUserPage(UserPageReqVO reqVO);

    /**
     * 查询用户
     *
     * @param id 用户编号
     * @return 用户
     */
    AdminUserDO getUser(Long id);

    /**
     * 查询指定部门的用户列表
     *
     * @param deptIds 部门编号数组
     * @return 用户列表
     */
    List<AdminUserDO> getUserListByDeptIds(Collection<Long> deptIds);

    /**
     * 查询指定岗位的用户列表
     *
     * @param postIds 岗位编号数组
     * @return 用户列表
     */
    List<AdminUserDO> getUserListByPostIds(Collection<Long> postIds);

    /**
     * 按编号查询用户列表
     *
     * @param ids 用户编号数组
     * @return 用户列表
     */
    List<AdminUserDO> getUserList(Collection<Long> ids);

    /**
     * 查询全部用户列表
     *
     * @return 用户列表
     */
    List<AdminUserDO> getUserList();

    /**
     * 校验用户们是否有效。如下情况，视为无效：
     * 1. 用户编号不存在
     * 2. 用户被禁用
     *
     * @param ids 用户编号数组
     */
    void validateUserList(Collection<Long> ids);

    /**
     * 校验用户存在且未被禁用
     *
     * @param id 用户编号
     * @return 有效的用户
     */
    AdminUserDO validateUser(Long id);

    /**
     * 查询指定编号的用户 Map
     *
     * @param ids 用户编号数组
     * @return 用户 Map
     */
    default Map<Long, AdminUserDO> getUserMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return new HashMap<>();
        }
        return CollectionUtils.convertMap(getUserList(ids), AdminUserDO::getId);
    }

    /**
     * 按昵称模糊查询用户列表
     *
     * @param nickname 昵称
     * @return 用户列表
     */
    List<AdminUserDO> getUserListByNickname(String nickname);

    /**
     * 批量导入用户
     *
     * @param importUsers     导入用户列表
     * @param isUpdateSupport 是否支持更新
     * @return 导入结果
     */
    UserImportRespVO importUserList(List<UserImportExcelVO> importUsers, boolean isUpdateSupport);

    /**
     * 查询指定状态的用户列表
     *
     * @param status 状态
     * @return 用户列表
     */
    List<AdminUserDO> getUserListByStatus(Integer status);

    /**
     * 查询指定状态和部门的用户列表
     *
     * @param status 状态
     * @param deptId 部门编号，{@code null} 表示不筛选部门
     * @return 用户列表
     */
    List<AdminUserDO> getUserListByStatus(Integer status, @Nullable Long deptId);

    /**
     * 判断密码是否匹配
     *
     * @param rawPassword 未加密的密码
     * @param encodedPassword 加密后的密码
     * @return 是否匹配
     */
    boolean isPasswordMatch(String rawPassword, String encodedPassword);

}
