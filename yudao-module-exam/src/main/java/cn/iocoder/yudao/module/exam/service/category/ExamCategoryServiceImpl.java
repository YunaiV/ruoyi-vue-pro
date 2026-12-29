package cn.iocoder.yudao.module.exam.service.category;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategoryListReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategorySaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.mysql.category.ExamCategoryMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionService;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;

/**
 * 考试分类 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class ExamCategoryServiceImpl implements ExamCategoryService {


    @Resource
    private ExamCategoryMapper categoryMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamBankService bankService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamQuestionService questionService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamPaperService paperService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private ExamExaminationService examService;

    @Override
    public Long createCategory(ExamCategorySaveReqVO createReqVO) {
        // 1.1 校验父级分类的有效性
        validateParentCategory(null, createReqVO.getType(), createReqVO.getParentId());
        // 1.2 校验分类名称的唯一性
        validateCategoryNameUnique(null, createReqVO.getType(), createReqVO.getParentId(), createReqVO.getName());

        // 2. 插入
        ExamCategoryDO category = BeanUtils.toBean(createReqVO, ExamCategoryDO.class);
        categoryMapper.insert(category);
        return category.getId();
    }

    @Override
    public void updateCategory(ExamCategorySaveReqVO updateReqVO) {
        // 1.1 校验存在；类型以数据库为准
        ExamCategoryDO category = validateCategoryExists(updateReqVO.getId());
        updateReqVO.setType(category.getType());
        // 1.2 校验父级分类的有效性
        validateParentCategory(updateReqVO.getId(), updateReqVO.getType(), updateReqVO.getParentId());
        // 1.3 校验分类名称的唯一性
        validateCategoryNameUnique(updateReqVO.getId(), updateReqVO.getType(), updateReqVO.getParentId(),
                updateReqVO.getName());

        // 2. 更新
        ExamCategoryDO updateObj = BeanUtils.toBean(updateReqVO, ExamCategoryDO.class);
        categoryMapper.updateById(updateObj);
    }

    /**
     * 校验父级分类是否合法：不能是自己、必须存在且类型一致、不能是自己的下级
     *
     * @param id 分类编号，新增时为空
     * @param type 分类类型
     * @param parentId 父级分类编号
     */
    @VisibleForTesting
    void validateParentCategory(Long id, Integer type, Long parentId) {
        if (parentId == null || ObjUtil.equal(parentId, ExamCategoryDO.PARENT_ID_ROOT)) {
            return;
        }
        // 1. 不能设置自己为父级
        if (ObjUtil.equal(id, parentId)) {
            throw exception(CATEGORY_PARENT_ERROR);
        }
        // 2. 父级存在，且类型一致
        ExamCategoryDO parent = categoryMapper.selectById(parentId);
        if (parent == null || ObjUtil.notEqual(parent.getType(), type)) {
            throw exception(CATEGORY_PARENT_NOT_EXISTS);
        }
        // 3. 向上追溯父链，父级不能是自己的下级，避免形成环路
        if (id == null) { // id 为空，说明新增，不需要考虑环路
            return;
        }
        // 已追溯过的分类编号；脏数据成环时退出，避免死循环
        Set<Long> visited = new HashSet<>();
        while (visited.add(parent.getId())) {
            // 3.1 校验环路
            Long ancestorId = parent.getParentId();
            if (ObjUtil.equal(id, ancestorId)) {
                throw exception(CATEGORY_PARENT_ERROR);
            }
            // 3.2 继续追溯上一级
            if (ancestorId == null || ObjUtil.equal(ancestorId, ExamCategoryDO.PARENT_ID_ROOT)) {
                break;
            }
            parent = categoryMapper.selectById(ancestorId);
            if (parent == null) {
                break;
            }
        }
    }

    /**
     * 校验同类型、同父级下，分类名称是否唯一
     *
     * @param id 分类编号，新增时为空
     * @param type 分类类型
     * @param parentId 父级分类编号
     * @param name 分类名称
     */
    @VisibleForTesting
    void validateCategoryNameUnique(Long id, Integer type, Long parentId, String name) {
        ExamCategoryDO category = categoryMapper.selectByTypeAndParentIdAndName(type, parentId, name);
        if (category == null) {
            return;
        }
        // id 为空表示新增，查到同名分类即重复
        if (ObjUtil.notEqual(category.getId(), id)) {
            throw exception(CATEGORY_NAME_DUPLICATE, name);
        }
    }

    @Override
    public void updateCategoryStatus(Long id, Integer status) {
        // 校验存在
        validateCategoryExists(id);

        // 更新
        ExamCategoryDO updateObj = new ExamCategoryDO().setId(id).setStatus(status);
        categoryMapper.updateById(updateObj);
    }

    @Override
    public void deleteCategory(Long id) {
        // 1.1 校验存在
        ExamCategoryDO category = validateCategoryExists(id);
        // 1.2 校验没有下级
        if (categoryMapper.selectCountByParentId(id) > 0) {
            throw exception(CATEGORY_HAS_CHILDREN);
        }
        // 1.3 校验没有被使用
        // 被引用的数据条数；没有引用时为空
        Long usedCount = getCategoryUsedCountMap(category.getType(), Collections.singleton(id)).get(id);
        if (usedCount != null && usedCount > 0) {
            throw exception(CATEGORY_USED, usedCount);
        }

        // 2. 删除
        categoryMapper.deleteById(id);
    }

    @VisibleForTesting
    ExamCategoryDO validateCategoryExists(Long id) {
        ExamCategoryDO category = categoryMapper.selectById(id);
        if (category == null) {
            throw exception(CATEGORY_NOT_EXISTS);
        }
        return category;
    }

    @Override
    public void validateCategory(Long id, Integer type) {
        validateCategoryList(Collections.singleton(id), type);
    }

    @Override
    public void validateCategoryList(Collection<Long> ids, Integer type) {
        // 1. 过滤未分类
        Set<Long> categoryIds = convertSet(ids, id -> id,
                id -> id != null && ObjUtil.notEqual(id, ExamCategoryDO.PARENT_ID_ROOT));
        if (CollUtil.isEmpty(categoryIds)) {
            return;
        }

        // 2. 批量查询后，逐个校验存在、类型一致，且自身与全部上级都启用
        Map<Long, ExamCategoryDO> categoryMap = getCategoryMap(categoryIds);
        List<ExamCategoryDO> enableCategories = getEnableCategoryList(type);
        Set<Long> enableCategoryIds = convertSet(enableCategories, ExamCategoryDO::getId);
        for (Long categoryId : categoryIds) {
            ExamCategoryDO category = categoryMap.get(categoryId);
            if (category == null || ObjUtil.notEqual(category.getType(), type)) {
                throw exception(CATEGORY_NOT_EXISTS);
            }
            if (!enableCategoryIds.contains(categoryId)) {
                throw exception(CATEGORY_DISABLED, category.getName());
            }
        }
    }

    @Override
    public ExamCategoryDO getCategory(Long id) {
        return categoryMapper.selectById(id);
    }

    @Override
    public List<ExamCategoryDO> getCategoryList(ExamCategoryListReqVO listReqVO) {
        List<ExamCategoryDO> categories = categoryMapper.selectListByType(listReqVO.getType());
        if (StrUtil.isBlank(listReqVO.getName()) && listReqVO.getStatus() == null) {
            return categories;
        }
        // 命中的分类，连同它的全部上级一起返回
        Map<Long, ExamCategoryDO> categoryMap = convertMap(categories, ExamCategoryDO::getId);
        Set<Long> ids = new HashSet<>();
        for (ExamCategoryDO category : categories) {
            boolean nameMatched = StrUtil.isBlank(listReqVO.getName())
                    || StrUtil.containsIgnoreCase(category.getName(), listReqVO.getName().trim());
            boolean statusMatched = listReqVO.getStatus() == null
                    || ObjUtil.equal(category.getStatus(), listReqVO.getStatus());
            if (!nameMatched || !statusMatched) {
                continue;
            }
            ExamCategoryDO current = category;
            while (current != null && ids.add(current.getId())) {
                current = categoryMap.get(current.getParentId());
            }
        }
        return filterList(categories, category -> ids.contains(category.getId()));
    }

    @Override
    public List<ExamCategoryDO> getEnableCategoryList(Integer type) {
        List<ExamCategoryDO> categories = categoryMapper.selectListByType(type);
        Map<Long, ExamCategoryDO> categoryMap = convertMap(categories, ExamCategoryDO::getId);
        return filterList(categories, category -> isEnableWithParents(categoryMap, category));
    }

    @Override
    public List<ExamCategoryDO> getSimpleCategoryList(Integer type, Integer status) {
        // 启用：自身与全部上级都启用，与保存时的校验口径一致
        if (CommonStatusEnum.isEnable(status)) {
            return getEnableCategoryList(type);
        }
        List<ExamCategoryDO> categories = categoryMapper.selectListByType(type);
        if (status == null) {
            return categories;
        }
        return filterList(categories, category -> ObjUtil.equal(category.getStatus(), status));
    }

    /**
     * 判断分类自身与全部上级是否都启用
     *
     * 上级缺失或脏数据成环时，视为未启用
     *
     * @param categoryMap 分类 Map
     * @param category 分类
     * @return 是否启用
     */
    private boolean isEnableWithParents(Map<Long, ExamCategoryDO> categoryMap, ExamCategoryDO category) {
        // 当前检查的分类；从自身开始逐级向上
        ExamCategoryDO current = category;
        // 已检查过的分类编号；脏数据成环时退出，避免死循环
        Set<Long> visited = new HashSet<>();
        while (current != null && visited.add(current.getId())) {
            if (CommonStatusEnum.isDisable(current.getStatus())) {
                return false;
            }
            if (ObjUtil.equal(current.getParentId(), ExamCategoryDO.PARENT_ID_ROOT)) {
                return true;
            }
            current = categoryMap.get(current.getParentId());
        }
        return false;
    }

    @Override
    public List<ExamCategoryDO> getCategoryList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return categoryMapper.selectByIds(ids);
    }

    @Override
    public Set<Long> getCategoryIdsWithChildren(Long id) {
        ExamCategoryDO category = categoryMapper.selectById(id);
        if (category == null) {
            return Collections.singleton(id);
        }
        List<ExamCategoryDO> categories = categoryMapper.selectListByType(category.getType());
        return getChildIds(categories, id);
    }

    @Override
    public Map<Long, Long> getCategoryUsedCountMap(Integer type, Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyMap();
        }
        if (ObjUtil.equal(type, ExamCategoryTypeEnum.BANK.getType())) {
            return bankService.getBankCountMapByCategoryIds(ids);
        }
        if (ObjUtil.equal(type, ExamCategoryTypeEnum.PAPER.getType())) {
            return paperService.getPaperCountMapByCategoryIds(ids);
        }
        if (ObjUtil.equal(type, ExamCategoryTypeEnum.EXAM.getType())) {
            return examService.getExamCountMapByCategoryIds(ids);
        }
        // 知识点：被试题使用，或被试卷的抽题规则使用；查询结果可能是不可变 Map，因此复制后再合并
        Map<Long, Long> questionCountMap = questionService.getQuestionCountMapByKnowledgeIds(ids);
        Map<Long, Long> ruleCountMap = paperService.getPaperRuleCountMapByKnowledgeIds(ids);
        Map<Long, Long> countMap = new HashMap<>(questionCountMap);
        ruleCountMap.forEach((id, count) -> countMap.merge(id, count, Long::sum));
        return countMap;
    }

    // ========== 树的计算 ==========

    /**
     * 获得分类自身与全部下级的编号
     *
     * @param categories 同类型的分类列表
     * @param id 分类编号
     * @return 编号集合，包含自身
     */
    private Set<Long> getChildIds(List<ExamCategoryDO> categories, Long id) {
        Set<Long> ids = new HashSet<>();
        ids.add(id);
        // 每一轮收集下一级，直到没有新增
        boolean changed = true;
        while (changed) {
            changed = false;
            for (ExamCategoryDO category : categories) {
                if (ids.contains(category.getParentId()) && ids.add(category.getId())) {
                    changed = true;
                }
            }
        }
        return ids;
    }

}
