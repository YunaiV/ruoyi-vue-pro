package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategoryListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategorySaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCategoryMapper;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课程分类 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsCategoryServiceImpl implements LmsCategoryService {

    @Resource
    private LmsCategoryMapper categoryMapper;

    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsCourseService courseService;
    @Resource
    @Lazy // 延迟，避免循环依赖报错
    private LmsPlanService planService;

    @Override
    public Long createCategory(LmsCategorySaveReqVO createReqVO) {
        // 1.1 校验父分类
        validateParentCategory(null, createReqVO.getParentId());
        // 1.2 校验同级名称唯一
        validateCategoryNameUnique(null, createReqVO.getParentId(), createReqVO.getName());

        // 2. 插入分类
        LmsCategoryDO category = BeanUtils.toBean(createReqVO, LmsCategoryDO.class);
        categoryMapper.insert(category);
        return category.getId();
    }

    @Override
    public void updateCategory(LmsCategorySaveReqVO updateReqVO) {
        // 1.1 校验存在
        validateCategoryExists(updateReqVO.getId());
        // 1.2 校验父分类
        validateParentCategory(updateReqVO.getId(), updateReqVO.getParentId());
        // 1.3 校验同级名称唯一
        validateCategoryNameUnique(updateReqVO.getId(), updateReqVO.getParentId(), updateReqVO.getName());

        // 2. 更新分类
        LmsCategoryDO updateObj = BeanUtils.toBean(updateReqVO, LmsCategoryDO.class);
        categoryMapper.updateById(updateObj);
    }

    @VisibleForTesting
    void validateParentCategory(Long id, Long parentId) {
        if (LmsCategoryDO.PARENT_ID_ROOT.equals(parentId)) {
            return;
        }
        // 1. 不能设置自己为父分类
        if (ObjUtil.equals(id, parentId)) {
            throw exception(CATEGORY_PARENT_IS_SELF_OR_CHILD);
        }
        // 2.1 父分类不存在
        LmsCategoryDO parent = categoryMapper.selectById(parentId);
        if (parent == null) {
            throw exception(CATEGORY_PARENT_NOT_EXISTS);
        }
        // 2.2 父分类未启用
        if (CommonStatusEnum.isDisable(parent.getStatus())) {
            throw exception(CATEGORY_DISABLED, parent.getName());
        }
        // 3. 递归校验父分类，如果父分类是自己的子分类，则报错，避免形成环路
        if (id == null) { // id 为空，说明新增，不需要考虑环路
            return;
        }
        for (int i = 0; i < Short.MAX_VALUE; i++) {
            // 3.1 校验环路
            parentId = parent.getParentId();
            if (ObjUtil.equals(id, parentId)) {
                throw exception(CATEGORY_PARENT_IS_SELF_OR_CHILD);
            }
            // 3.2 继续递归下一级父分类
            if (parentId == null || LmsCategoryDO.PARENT_ID_ROOT.equals(parentId)) {
                break;
            }
            parent = categoryMapper.selectById(parentId);
            if (parent == null) {
                break;
            }
        }
    }

    @VisibleForTesting
    void validateCategoryNameUnique(Long id, Long parentId, String name) {
        LmsCategoryDO category = categoryMapper.selectByParentIdAndName(parentId, name);
        if (category != null && ObjUtil.notEqual(category.getId(), id)) {
            throw exception(CATEGORY_NAME_DUPLICATE);
        }
    }

    @Override
    public void deleteCategory(Long id) {
        // 1.1 校验存在
        validateCategoryExists(id);
        // 1.2 校验没有子分类
        if (categoryMapper.selectCountByParentId(id) > 0) {
            throw exception(CATEGORY_HAS_CHILDREN);
        }
        // 1.3 校验没有被课程、培训计划使用
        if (courseService.getCourseCountByCategoryId(id) > 0) {
            throw exception(CATEGORY_USED_BY_COURSE);
        }
        if (planService.getPlanCountByCategoryId(id) > 0) {
            throw exception(CATEGORY_USED_BY_PLAN);
        }

        // 2. 删除分类
        categoryMapper.deleteById(id);
    }

    @VisibleForTesting
    LmsCategoryDO validateCategoryExists(Long id) {
        LmsCategoryDO category = id == null ? null : categoryMapper.selectById(id);
        if (category == null) {
            throw exception(CATEGORY_NOT_EXISTS);
        }
        return category;
    }

    @Override
    public LmsCategoryDO validateCategoryEnabled(Long id) {
        LmsCategoryDO category = validateCategoryExists(id);
        if (CommonStatusEnum.isDisable(category.getStatus())) {
            throw exception(CATEGORY_DISABLED, category.getName());
        }
        return category;
    }

    @Override
    public void validateCategoryList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        Map<Long, LmsCategoryDO> categoryMap = getCategoryMap(ids);
        ids.forEach(id -> {
            LmsCategoryDO category = categoryMap.get(id);
            if (category == null) {
                throw exception(CATEGORY_NOT_EXISTS);
            }
            if (CommonStatusEnum.isDisable(category.getStatus())) {
                throw exception(CATEGORY_DISABLED, category.getName());
            }
        });
    }

    @Override
    public LmsCategoryDO getCategory(Long id) {
        return categoryMapper.selectById(id);
    }

    @Override
    public List<LmsCategoryDO> getCategoryList(LmsCategoryListReqVO listReqVO) {
        return categoryMapper.selectList(listReqVO);
    }

    @Override
    public List<LmsCategoryDO> getCategoryList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return categoryMapper.selectByIds(ids);
    }

    @Override
    public Set<Long> getCategoryIdsWithChildren(Long id) {
        if (id == null) {
            return null;
        }
        Set<Long> categoryIds = new HashSet<>();
        categoryIds.add(id);
        // 遍历每一层
        Collection<Long> parentIds = Collections.singleton(id);
        for (int i = 0; i < Short.MAX_VALUE; i++) { // 使用 Short.MAX_VALUE 避免 bug 场景下，存在死循环
            // 查询当前层，所有的子分类
            List<LmsCategoryDO> categories = categoryMapper.selectListByParentIds(parentIds);
            // 如果没有子分类，则结束遍历
            if (CollUtil.isEmpty(categories)) {
                break;
            }
            // 如果有子分类，继续遍历下一层
            parentIds = convertSet(categories, LmsCategoryDO::getId);
            categoryIds.addAll(parentIds);
        }
        return categoryIds;
    }

}
