package cn.iocoder.yudao.module.system.api.dept;

import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.dal.dataobject.dept.DeptDO;
import cn.iocoder.yudao.module.system.service.dept.DeptService;
import org.springframework.stereotype.Service;

import jakarta.annotation.Resource;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 部门 API 实现类
 *
 * @author 芋道源码
 */
@Service
public class DeptApiImpl implements DeptApi {

    @Resource
    private DeptService deptService;

    @Override
    @DataPermission(enable = false) // 忽略数据权限，跨模块 API 查询以数据拼接为主
    public DeptRespDTO getDept(Long id) {
        DeptDO dept = deptService.getDept(id);
        return BeanUtils.toBean(dept, DeptRespDTO.class);
    }

    @Override
    @DataPermission(enable = false) // 忽略数据权限，跨模块 API 查询以数据拼接为主
    public List<DeptRespDTO> getDeptList(Collection<Long> ids) {
        List<DeptDO> depts = deptService.getDeptList(ids);
        return BeanUtils.toBean(depts, DeptRespDTO.class);
    }

    @Override
    @DataPermission(enable = false) // 忽略数据权限；接口默认方法内部调用 getDeptList 不经过代理，需要单独声明
    public Map<Long, DeptRespDTO> getDeptMap(Collection<Long> ids) {
        return DeptApi.super.getDeptMap(ids);
    }

    @Override
    @DataPermission(enable = false) // 忽略数据权限，避免跨模块校验部门存在性时，被部门数据权限误拦
    public void validateDeptList(Collection<Long> ids) {
        deptService.validateDeptList(ids);
    }

    @Override
    @DataPermission(enable = false) // 忽略数据权限；接口默认方法内部调用 getChildDeptList 不经过代理，需要单独声明
    public List<DeptRespDTO> getChildDeptList(Long id) {
        return DeptApi.super.getChildDeptList(id);
    }

    @Override
    @DataPermission(enable = false) // 忽略数据权限，跨模块 API 查询需要完整的子部门
    public List<DeptRespDTO> getChildDeptList(Collection<Long> ids) {
        List<DeptDO> childDepts = deptService.getChildDeptList(ids);
        return BeanUtils.toBean(childDepts, DeptRespDTO.class);
    }

    @Override
    @DataPermission(enable = false) // 忽略数据权限，用户通常没有上级部门的数据权限
    public List<DeptRespDTO> getParentDeptList(Long id) {
        List<DeptDO> parentDepts = deptService.getParentDeptList(id);
        return BeanUtils.toBean(parentDepts, DeptRespDTO.class);
    }

}
