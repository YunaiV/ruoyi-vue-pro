package cn.iocoder.yudao.module.system.api.dept;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.collection.CollectionUtils;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 部门 API 接口
 *
 * @author 芋道源码
 */
public interface DeptApi {

    /**
     * 查询部门
     *
     * @param id 部门编号
     * @return 部门信息
     */
    DeptRespDTO getDept(Long id);

    /**
     * 按编号查询部门列表
     *
     * @param ids 部门编号数组
     * @return 部门列表
     */
    List<DeptRespDTO> getDeptList(Collection<Long> ids);

    /**
     * 校验部门们是否有效。如下情况，视为无效：
     * 1. 部门编号不存在
     * 2. 部门被禁用
     *
     * @param ids 部门编号数组
     */
    void validateDeptList(Collection<Long> ids);

    /**
     * 查询指定编号的部门 Map
     *
     * @param ids 部门编号数组
     * @return 部门 Map
     */
    default Map<Long, DeptRespDTO> getDeptMap(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        List<DeptRespDTO> list = getDeptList(ids);
        return CollectionUtils.convertMap(list, DeptRespDTO::getId);
    }

    /**
     * 查询指定部门的所有子部门
     *
     * @param id 部门编号
     * @return 子部门列表
     */
    default List<DeptRespDTO> getChildDeptList(Long id) {
        return getChildDeptList(Collections.singleton(id));
    }

    /**
     * 查询指定部门的所有子部门
     *
     * @param ids 部门编号数组
     * @return 子部门列表
     */
    List<DeptRespDTO> getChildDeptList(Collection<Long> ids);

    /**
     * 查询指定部门及其所有子部门的编号
     *
     * @param ids 部门编号数组
     * @return 部门编号集合，包含指定部门自身
     */
    default Set<Long> getSelfAndChildDeptIdList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return new HashSet<>();
        }
        Set<Long> deptIds = new HashSet<>(ids);
        List<DeptRespDTO> children = getChildDeptList(ids);
        deptIds.addAll(CollectionUtils.convertSet(children, DeptRespDTO::getId));
        return deptIds;
    }

    /**
     * 查询指定部门的所有父部门
     *
     * 按直属父部门到根部门的顺序返回，不包含指定部门自身。
     *
     * @param id 部门编号
     * @return 父部门列表
     */
    List<DeptRespDTO> getParentDeptList(Long id);

}
