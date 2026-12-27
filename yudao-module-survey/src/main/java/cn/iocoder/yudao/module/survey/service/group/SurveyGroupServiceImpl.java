package cn.iocoder.yudao.module.survey.service.group;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.group.vo.SurveyGroupSaveReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.group.SurveyGroupDO;
import cn.iocoder.yudao.module.survey.dal.mysql.group.SurveyGroupMapper;
import cn.iocoder.yudao.module.survey.service.survey.SurveyService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷分组 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyGroupServiceImpl implements SurveyGroupService {

    @Resource
    private SurveyGroupMapper groupMapper;

    @Resource
    @Lazy // 延迟加载，解决循环依赖
    private SurveyService surveyService;

    @Override
    public Long createGroup(SurveyGroupSaveReqVO createReqVO) {
        // 1. 校验
        validateParent(null, createReqVO.getParentId());
        validateNameUnique(null, createReqVO.getParentId(), createReqVO.getName());

        // 2. 插入
        SurveyGroupDO group = BeanUtils.toBean(createReqVO, SurveyGroupDO.class);
        groupMapper.insert(group);
        return group.getId();
    }

    @Override
    public void updateGroup(SurveyGroupSaveReqVO updateReqVO) {
        // 1. 校验
        validateGroupExists(updateReqVO.getId());
        validateParent(updateReqVO.getId(), updateReqVO.getParentId());
        validateNameUnique(updateReqVO.getId(), updateReqVO.getParentId(), updateReqVO.getName());

        // 2. 更新
        groupMapper.updateById(BeanUtils.toBean(updateReqVO, SurveyGroupDO.class));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteGroup(Long id) {
        // 1.1 校验存在
        validateGroupExists(id);
        // 1.2 校验没有下级分组
        if (groupMapper.selectCountByParentId(id) > 0) {
            throw exception(GROUP_DELETE_FAIL_HAS_CHILDREN);
        }

        // 2.1 删除分组
        groupMapper.deleteById(id);
        // 2.2 问卷移到未分组
        surveyService.updateSurveyListGroupIdNullByGroupId(id);
    }

    @Override
    public SurveyGroupDO getGroup(Long id) {
        return id == null ? null : groupMapper.selectById(id);
    }

    @Override
    public List<SurveyGroupDO> getGroupList(SurveyGroupListReqVO listReqVO) {
        return groupMapper.selectList(listReqVO);
    }

    @Override
    public void validateGroup(Long id) {
        if (id != null) {
            validateGroupExists(id);
        }
    }

    @Override
    public List<Long> getGroupIdListWithChildren(Long id) {
        if (id == null) {
            return Collections.emptyList();
        }
        // 1. 分组不存在时，不返回任何编号
        List<SurveyGroupDO> groups = getGroupList(new SurveyGroupListReqVO());
        if (!CollUtil.contains(groups, group -> ObjUtil.equal(group.getId(), id))) {
            return Collections.emptyList();
        }

        // 2. 逐层向下查找；循环次数以分组数量为上限，避免层级数据异常时死循环
        List<Long> ids = new ArrayList<>();
        ids.add(id);
        List<Long> parentIds = Collections.singletonList(id);
        for (int i = 0; i < groups.size() && CollUtil.isNotEmpty(parentIds); i++) {
            List<Long> currentParentIds = parentIds;
            parentIds = convertList(groups, SurveyGroupDO::getId, group -> currentParentIds.contains(group.getParentId()));
            ids.addAll(parentIds);
        }
        return ids;
    }

    /**
     * 校验分组存在
     */
    @VisibleForTesting
    SurveyGroupDO validateGroupExists(Long id) {
        SurveyGroupDO group = getGroup(id);
        if (group == null) {
            throw exception(GROUP_NOT_EXISTS);
        }
        return group;
    }

    /**
     * 校验父分组有效，且不是自己或自己的下级分组
     */
    @VisibleForTesting
    void validateParent(Long id, Long parentId) {
        if (ObjUtil.equal(parentId, SurveyGroupDO.PARENT_ID_ROOT)) {
            return;
        }
        // 1. 不能设置自己为父分组
        if (ObjUtil.equal(id, parentId)) {
            throw exception(GROUP_PARENT_ERROR);
        }
        // 2. 父分组不存在
        SurveyGroupDO parent = validateGroupExists(parentId);
        // 3. 递归校验父分组，如果父分组是自己的下级分组，则报错，避免形成环路
        if (id == null) { // id 为空，说明新增，不需要考虑环路
            return;
        }
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            // 3.1 校验环路
            parentId = parent.getParentId();
            if (ObjUtil.equal(id, parentId)) {
                throw exception(GROUP_PARENT_IS_CHILD);
            }
            // 3.2 继续递归上一级父分组
            if (ObjUtil.equal(parentId, SurveyGroupDO.PARENT_ID_ROOT)) {
                break;
            }
            parent = groupMapper.selectById(parentId);
            if (parent == null) {
                break;
            }
        }
    }

    /**
     * 校验同级分组的名称唯一
     */
    @VisibleForTesting
    void validateNameUnique(Long id, Long parentId, String name) {
        SurveyGroupDO group = groupMapper.selectByParentIdAndName(parentId, name);
        if (group != null && ObjUtil.notEqual(group.getId(), id)) {
            throw exception(GROUP_NAME_DUPLICATE);
        }
    }

}
