package cn.iocoder.yudao.module.mes.service.dv.machinery;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.dv.machinery.vo.type.MesDvMachineryTypeListReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.dv.machinery.vo.type.MesDvMachineryTypeSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.dv.machinery.MesDvMachineryTypeDO;
import cn.iocoder.yudao.module.mes.dal.mysql.dv.machinery.MesDvMachineryTypeMapper;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

/**
 * MES 设备类型 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class MesDvMachineryTypeServiceImpl implements MesDvMachineryTypeService {

    @Resource
    private MesDvMachineryTypeMapper machineryTypeMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private MesDvMachineryService machineryService;

    @Override
    public Long createMachineryType(MesDvMachineryTypeSaveReqVO createReqVO) {
        // 校验
        validateMachineryTypeSaveData(createReqVO);

        // 插入
        MesDvMachineryTypeDO machineryType = BeanUtils.toBean(createReqVO, MesDvMachineryTypeDO.class);
        machineryTypeMapper.insert(machineryType);
        return machineryType.getId();
    }

    @Override
    public void updateMachineryType(MesDvMachineryTypeSaveReqVO updateReqVO) {
        // 校验
        validateMachineryTypeSaveData(updateReqVO);

        // 更新
        MesDvMachineryTypeDO updateObj = BeanUtils.toBean(updateReqVO, MesDvMachineryTypeDO.class);
        machineryTypeMapper.updateById(updateObj);
    }

    @Override
    public void deleteMachineryType(Long id) {
        // 1.1 校验存在
        validateMachineryTypeExists(id);
        // 1.2 校验是否有子类型
        if (machineryTypeMapper.selectCountByParentId(id) > 0) {
            throw exception(DV_MACHINERY_TYPE_EXITS_CHILDREN);
        }
        // 1.3 校验是否有设备
        if (machineryService.getMachineryCountByMachineryTypeId(id) > 0) {
            throw exception(DV_MACHINERY_TYPE_HAS_MACHINERY);
        }

        // 2. 删除
        machineryTypeMapper.deleteById(id);
    }

    /**
     * 校验设备类型的保存数据：更新时记录存在，父类型有效，名称在同一父类型下唯一，编码唯一
     */
    @VisibleForTesting
    void validateMachineryTypeSaveData(MesDvMachineryTypeSaveReqVO saveReqVO) {
        if (saveReqVO.getId() != null) {
            validateMachineryTypeExists(saveReqVO.getId());
        }
        // 校验父级节点有效性
        validateParentMachineryType(saveReqVO.getId(), saveReqVO.getParentId());
        // 校验类型名称唯一性
        validateMachineryTypeNameUnique(saveReqVO.getId(), saveReqVO.getParentId(), saveReqVO.getName());
        // 校验类型编码唯一性
        validateMachineryTypeCodeUnique(saveReqVO.getId(), saveReqVO.getParentId(), saveReqVO.getCode());
    }

    /**
     * 校验设备类型存在
     */
    @VisibleForTesting
    void validateMachineryTypeExists(Long id) {
        if (machineryTypeMapper.selectById(id) == null) {
            throw exception(DV_MACHINERY_TYPE_NOT_EXISTS);
        }
    }

    /**
     * 校验父类型有效：不能是自己，父类型必须存在，且不能是自己的子孙类型（防止成环）
     */
    @VisibleForTesting
    void validateParentMachineryType(Long id, Long parentId) {
        if (parentId == null || MesDvMachineryTypeDO.PARENT_ID_ROOT.equals(parentId)) {
            return;
        }
        // 1. 不能设置自己为父类型
        if (Objects.equals(id, parentId)) {
            throw exception(DV_MACHINERY_TYPE_PARENT_ERROR);
        }
        // 2. 父类型不存在
        MesDvMachineryTypeDO parentType = machineryTypeMapper.selectById(parentId);
        if (parentType == null) {
            throw exception(DV_MACHINERY_TYPE_PARENT_NOT_EXITS);
        }
        // 3. 递归校验父类型，如果父类型是自己的子类型，则报错，避免形成环路
        if (id == null) { // id 为空，说明新增，不需要考虑环路
            return;
        }
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            // 3.1 校验环路
            parentId = parentType.getParentId();
            if (Objects.equals(id, parentId)) {
                throw exception(DV_MACHINERY_TYPE_PARENT_IS_CHILD);
            }
            // 3.2 继续递归下一级父类型
            if (parentId == null || MesDvMachineryTypeDO.PARENT_ID_ROOT.equals(parentId)) {
                break;
            }
            parentType = machineryTypeMapper.selectById(parentId);
            if (parentType == null) {
                break;
            }
        }
    }

    /**
     * 校验类型名称在同一父类型下唯一
     */
    @VisibleForTesting
    void validateMachineryTypeNameUnique(Long id, Long parentId, String name) {
        MesDvMachineryTypeDO machineryType = machineryTypeMapper.selectByParentIdAndName(parentId, name);
        if (machineryType == null) {
            return;
        }
        if (ObjUtil.notEqual(machineryType.getId(), id)) {
            throw exception(DV_MACHINERY_TYPE_NAME_DUPLICATE);
        }
    }

    /**
     * 校验类型编码唯一（全局唯一，不区分父类型）
     */
    @VisibleForTesting
    void validateMachineryTypeCodeUnique(Long id, Long parentId, String code) {
        MesDvMachineryTypeDO machineryType = machineryTypeMapper.selectByCode(code);
        if (machineryType == null) {
            return;
        }
        if (ObjUtil.notEqual(machineryType.getId(), id)) {
            throw exception(DV_MACHINERY_TYPE_CODE_DUPLICATE);
        }
    }

    @Override
    public MesDvMachineryTypeDO getMachineryType(Long id) {
        return machineryTypeMapper.selectById(id);
    }

    @Override
    public List<MesDvMachineryTypeDO> getMachineryTypeList(MesDvMachineryTypeListReqVO listReqVO) {
        return machineryTypeMapper.selectList(listReqVO);
    }

    @Override
    public List<MesDvMachineryTypeDO> getMachineryTypeList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return machineryTypeMapper.selectByIds(ids);
    }

    @Override
    public List<MesDvMachineryTypeDO> getChildMachineryTypeList(Long parentId) {
        List<MesDvMachineryTypeDO> allList = machineryTypeMapper.selectList(); // 类型总量小，全量查
        // 1. 构建 parentId -> children 的 Map（类似 menu 的 treeNodeMap 思路）
        Map<Long, List<MesDvMachineryTypeDO>> parentChildrenMap = new LinkedHashMap<>();
        allList.forEach(type -> parentChildrenMap
                .computeIfAbsent(type.getParentId(), k -> new ArrayList<>()).add(type));
        // 2. 收集所有后代节点
        List<MesDvMachineryTypeDO> result = new ArrayList<>();
        List<Long> parentIds = new ArrayList<>();
        parentIds.add(parentId);
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            if (i >= parentIds.size()) {
                break;
            }
            List<MesDvMachineryTypeDO> children = parentChildrenMap.get(parentIds.get(i));
            if (children == null) {
                continue;
            }
            for (MesDvMachineryTypeDO child : children) {
                result.add(child);
                parentIds.add(child.getId());
            }
        }
        return result;
    }

}
