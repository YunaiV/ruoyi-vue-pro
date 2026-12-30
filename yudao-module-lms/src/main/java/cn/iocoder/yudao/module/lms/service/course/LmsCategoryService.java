package cn.iocoder.yudao.module.lms.service.course;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategoryListReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.category.LmsCategorySaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCategoryDO;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * LMS 课程分类 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCategoryService {

    /**
     * 新增课程分类
     *
     * @param createReqVO 新增信息
     * @return 分类编号
     */
    Long createCategory(LmsCategorySaveReqVO createReqVO);

    /**
     * 更新课程分类
     *
     * @param updateReqVO 更新信息
     */
    void updateCategory(LmsCategorySaveReqVO updateReqVO);

    /**
     * 删除课程分类
     *
     * @param id 分类编号
     */
    void deleteCategory(Long id);

    /**
     * 校验课程分类存在且启用
     *
     * @param id 分类编号
     * @return 课程分类
     */
    LmsCategoryDO validateCategoryEnabled(Long id);

    /**
     * 校验课程分类列表都存在且启用
     *
     * @param ids 分类编号列表
     */
    void validateCategoryList(Collection<Long> ids);

    /**
     * 查询课程分类
     *
     * @param id 分类编号
     * @return 课程分类；不存在时返回 null
     */
    LmsCategoryDO getCategory(Long id);

    /**
     * 查询课程分类列表
     *
     * @param listReqVO 查询条件
     * @return 课程分类列表
     */
    List<LmsCategoryDO> getCategoryList(LmsCategoryListReqVO listReqVO);

    /**
     * 按编号查询课程分类列表
     *
     * @param ids 分类编号列表
     * @return 课程分类列表
     */
    List<LmsCategoryDO> getCategoryList(Collection<Long> ids);

    /**
     * 查询课程分类 Map
     *
     * @param ids 分类编号列表
     * @return 课程分类 Map，KEY 为分类编号
     */
    default Map<Long, LmsCategoryDO> getCategoryMap(Collection<Long> ids) {
        List<LmsCategoryDO> list = getCategoryList(ids);
        return convertMap(list, LmsCategoryDO::getId);
    }

    /**
     * 查询分类及其全部子分类的编号
     *
     * @param id 分类编号，允许为空
     * @return 分类编号；入参为空时返回 null，表示不限制分类
     */
    Set<Long> getCategoryIdsWithChildren(Long id);

}
