package cn.iocoder.yudao.module.lms.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.experimental.UtilityClass;

import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

// TODO @AI：修改下他们，默认忽略数据权
/**
 * LMS 组织查询工具类，用于分页按部门、昵称筛选；学员可以是任意部门的用户，所以忽略数据权限
 *
 * @author 芋道源码
 */
@UtilityClass
public class LmsOrgQueryUtils {

    /**
     * 查询部门及其全部子部门的编号
     *
     * @param deptApi 部门 API
     * @param deptId  部门编号，允许为空
     * @return 部门编号；未指定部门时返回 null，表示不筛选
     */
    public static Set<Long> getDeptIdsWithChildren(DeptApi deptApi, Long deptId) {
        if (deptId == null) {
            return null;
        }
        List<DeptRespDTO> childDepts = DataPermissionUtils.executeIgnore(() -> deptApi.getChildDeptList(deptId));
        Set<Long> deptIds = convertSet(childDepts, DeptRespDTO::getId);
        deptIds.add(deptId);
        return deptIds;
    }

    /**
     * 按昵称模糊查询用户编号
     *
     * @param adminUserApi 用户 API
     * @param nickname     用户昵称，允许为空
     * @return 用户编号；未指定昵称时返回 null，表示不筛选；没有匹配的用户时返回空集合
     */
    public static Set<Long> getUserIdsByNickname(AdminUserApi adminUserApi, String nickname) {
        if (StrUtil.isBlank(nickname)) {
            return null;
        }
        List<AdminUserRespDTO> users = DataPermissionUtils.executeIgnore(() -> adminUserApi.getUserListByNickname(nickname));
        return convertSet(users, AdminUserRespDTO::getId);
    }

}
