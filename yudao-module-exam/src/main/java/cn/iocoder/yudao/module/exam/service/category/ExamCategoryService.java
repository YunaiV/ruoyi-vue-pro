package cn.iocoder.yudao.module.exam.service.category;

import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategoryListReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.category.vo.ExamCategorySaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * 考试分类 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamCategoryService {

    /**
     * 新增考试分类
     *
     * @param createReqVO 新增信息
     * @return 编号
     */
    Long createCategory(@Valid ExamCategorySaveReqVO createReqVO);

    /**
     * 更新考试分类；类型创建后不可修改
     *
     * @param updateReqVO 更新信息
     */
    void updateCategory(@Valid ExamCategorySaveReqVO updateReqVO);

    /**
     * 更新考试分类状态；只更新自身，不级联下级
     *
     * @param id 编号
     * @param status 状态
     */
    void updateCategoryStatus(Long id, Integer status);

    /**
     * 删除考试分类
     *
     * @param id 编号
     */
    void deleteCategory(Long id);

    /**
     * 校验考试分类存在、类型一致，且自身与全部上级都启用
     *
     * @param id 编号；为空或 0 时表示未分类，不校验
     * @param type 类型
     */
    void validateCategory(Long id, Integer type);

    /**
     * 批量校验考试分类存在、类型一致，且自身与全部上级都启用
     *
     * @param ids 编号数组；其中为空或 0 的表示未分类，不校验
     * @param type 类型
     */
    void validateCategoryList(Collection<Long> ids, Integer type);

    /**
     * 查询考试分类
     *
     * @param id 编号
     * @return 考试分类
     */
    ExamCategoryDO getCategory(Long id);

    /**
     * 查询考试分类列表；命中下级时，保留它的全部上级，避免树断开
     *
     * @param listReqVO 查询条件
     * @return 考试分类列表
     */
    List<ExamCategoryDO> getCategoryList(ExamCategoryListReqVO listReqVO);

    /**
     * 查询自身与全部上级都启用的考试分类列表
     *
     * @param type 类型
     * @return 考试分类列表
     */
    List<ExamCategoryDO> getEnableCategoryList(Integer type);

    /**
     * 查询考试分类精简列表
     *
     * @param type 类型；为空时，查询全部类型
     * @param status 状态；为空时返回启用与停用的分类，启用时只返回自身与全部上级都启用的分类
     * @return 考试分类列表
     */
    List<ExamCategoryDO> getSimpleCategoryList(Integer type, Integer status);

    /**
     * 查询考试分类列表
     *
     * @param ids 编号数组
     * @return 考试分类列表
     */
    List<ExamCategoryDO> getCategoryList(Collection<Long> ids);

    /**
     * 查询考试分类 Map
     *
     * @param ids 编号数组
     * @return 考试分类 Map
     */
    default Map<Long, ExamCategoryDO> getCategoryMap(Collection<Long> ids) {
        return convertMap(getCategoryList(ids), ExamCategoryDO::getId);
    }

    /**
     * 查询考试分类自身与全部下级的编号
     *
     * @param id 编号
     * @return 编号集合；分类不存在时只包含自身
     */
    Set<Long> getCategoryIdsWithChildren(Long id);

    /**
     * 查询考试分类直接关联的数据条数
     *
     * @param type 类型
     * @param ids 编号数组
     * @return 分类编号与条数的映射，没有关联数据的分类不在其中
     */
    Map<Long, Long> getCategoryUsedCountMap(Integer type, Collection<Long> ids);

}
