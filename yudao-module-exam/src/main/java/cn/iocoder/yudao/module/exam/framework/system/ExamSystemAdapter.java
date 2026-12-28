package cn.iocoder.yudao.module.exam.framework.system;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.datapermission.core.util.DataPermissionUtils;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;

// TODO @AI：去掉这个。。。目前已经不需要了呀。
/**
 * 考试模块的系统用户、部门查询门面
 *
 * 考试的考生范围、阅卷人、证书等数据，需要跨部门查询用户与部门，所以统一在此忽略数据权限，
 * 业务代码不直接调用 {@link DataPermissionUtils#executeIgnore}
 *
 * @author HUIHUI
 */
@Component
public class ExamSystemAdapter {

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private DeptApi deptApi;

    // ========== 用户 ==========

    public AdminUserRespDTO getUser(Long id) {
        return adminUserApi.getUser(id);
    }

    public List<AdminUserRespDTO> getUserList(Collection<Long> ids) {
        return adminUserApi.getUserList(ids);
    }

    public Map<Long, AdminUserRespDTO> getUserMap(Collection<Long> ids) {
        return adminUserApi.getUserMap(ids);
    }

    public List<AdminUserRespDTO> getUserListByDeptIds(Collection<Long> deptIds) {
        return DataPermissionUtils.executeIgnore(() -> adminUserApi.getUserListByDeptIds(deptIds));
    }

    public List<AdminUserRespDTO> getUserListByNickname(String nickname) {
        return DataPermissionUtils.executeIgnore(() -> adminUserApi.getUserListByNickname(nickname));
    }

    public List<AdminUserRespDTO> getUserListByStatus(Integer status) {
        return DataPermissionUtils.executeIgnore(() -> adminUserApi.getUserListByStatus(status));
    }

    // ========== 部门 ==========

    public DeptRespDTO getDept(Long id) {
        return DataPermissionUtils.executeIgnore(() -> deptApi.getDept(id));
    }

    public Map<Long, DeptRespDTO> getDeptMap(Collection<Long> ids) {
        return DataPermissionUtils.executeIgnore(() -> deptApi.getDeptMap(ids));
    }

    /**
     * 获得部门及其全部下级部门的编号
     *
     * @param deptIds 部门编号数组
     * @return 部门编号集合，包含自身
     */
    public Set<Long> getDeptIdListWithChildren(Collection<Long> deptIds) {
        if (CollUtil.isEmpty(deptIds)) {
            return Collections.emptySet();
        }
        List<DeptRespDTO> children = DataPermissionUtils.executeIgnore(() -> deptApi.getChildDeptList(deptIds));
        Set<Long> result = new HashSet<>(deptIds);
        result.addAll(convertSet(children, DeptRespDTO::getId));
        return result;
    }

}
