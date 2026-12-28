package cn.iocoder.yudao.module.lms.service.course;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.datapermission.core.annotation.DataPermission;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategoryListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategorySaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCategoryMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.course.LmsCourseMapper;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanMapper;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 课程分类 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class LmsCategoryServiceImpl implements LmsCategoryService {

    // TODO @AI：这里貌似没遵守代码风格，跨模块了；
    @Resource
    private LmsCategoryMapper categoryMapper;
    @Resource
    private LmsCourseMapper courseMapper;
    @Resource
    private LmsPlanMapper planMapper;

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
        // 1. 校验父分类存在
        List<LmsCategoryDO> categories = categoryMapper.selectList();
        Map<Long, LmsCategoryDO> categoryMap = convertMap(categories, LmsCategoryDO::getId);
        LmsCategoryDO parent = categoryMap.get(parentId);
        if (parent == null) {
            throw exception(CATEGORY_PARENT_NOT_EXISTS);
        }
        // 2. 校验父分类已启用
        if (CommonStatusEnum.isDisable(parent.getStatus())) {
            throw exception(CATEGORY_DISABLED, parent.getName());
        }
        // 3. 校验父分类不是自身或下级，避免成环
        if (id != null && getSelfAndChildIds(categories, id).contains(parentId)) {
            throw exception(CATEGORY_PARENT_IS_SELF_OR_CHILD);
        }
    }

    @VisibleForTesting
    void validateCategoryNameUnique(Long id, Long parentId, String name) {
        LmsCategoryDO category = categoryMapper.selectByParentIdAndName(parentId, name);
        if (category != null && ObjUtil.notEqual(category.getId(), id)) {
            throw exception(CATEGORY_NAME_DUPLICATE);
        }
    }

    /**
     * 获得分类自身及其全部下级的编号
     *
     * @param categories 全部分类
     * @param id         分类编号
     * @return 自身及全部下级的编号
     */
    // TODO @AI：对齐 dept service 把，不要自己创造不同风格的代码噢；
    private static Set<Long> getSelfAndChildIds(Collection<LmsCategoryDO> categories, Long id) {
        Set<Long> ids = new HashSet<>();
        ids.add(id);
        boolean changed = true;
        while (changed) {
            changed = false;
            for (LmsCategoryDO category : categories) {
                if (ids.contains(category.getParentId()) && ids.add(category.getId())) {
                    changed = true;
                }
            }
        }
        return ids;
    }

    @Override
    @DataPermission(enable = false) // 删除校验需要统计全部引用的培训计划，所以忽略数据权限
    public void deleteCategory(Long id) {
        // 1.1 校验存在
        validateCategoryExists(id);
        // 1.2 校验没有子分类
        if (categoryMapper.selectCountByParentId(id) > 0) {
            throw exception(CATEGORY_HAS_CHILDREN);
        }
        // 1.3 校验没有被课程、培训计划使用
        if (courseMapper.selectCountByCategoryId(id) > 0) {
            throw exception(CATEGORY_USED_BY_COURSE);
        }
        if (planMapper.selectCountByCategoryId(id) > 0) {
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
        List<LmsCategoryDO> categories = categoryMapper.selectList();
        return getSelfAndChildIds(categories, id);
    }

}
