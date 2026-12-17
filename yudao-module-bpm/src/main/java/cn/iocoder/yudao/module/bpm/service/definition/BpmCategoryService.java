package cn.iocoder.yudao.module.bpm.service.definition;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.category.BpmCategoryPageReqVO;
import cn.iocoder.yudao.module.bpm.controller.admin.definition.vo.category.BpmCategorySaveReqVO;
import cn.iocoder.yudao.module.bpm.dal.dataobject.definition.BpmCategoryDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * BPM 流程分类 Service 接口
 *
 * @author 芋道源码
 */
public interface BpmCategoryService {

    /**
     * 新增流程分类
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createCategory(@Valid BpmCategorySaveReqVO createReqVO);

    /**
     * 更新流程分类
     *
     * @param updateReqVO 更新信息
     */
    void updateCategory(@Valid BpmCategorySaveReqVO updateReqVO);

    /**
     * 删除流程分类
     *
     * @param id 编号
     */
    void deleteCategory(Long id);

    /**
     * 查询流程分类
     *
     * @param id 编号
     * @return 流程分类
     */
    BpmCategoryDO getCategory(Long id);

    /**
     * 查询流程分类分页
     *
     * @param pageReqVO 分页查询
     * @return 流程分类分页
     */
    PageResult<BpmCategoryDO> getCategoryPage(BpmCategoryPageReqVO pageReqVO);

    /**
     * 查询指定编码的流程分类 Map
     *
     * @param codes 编码数组
     * @return 流程分类 Map
     */
    default Map<String, BpmCategoryDO> getCategoryMap(Collection<String> codes) {
        return convertMap(getCategoryListByCodes(codes), BpmCategoryDO::getCode);
    }

    /**
     * 按编码查询流程分类列表
     *
     * @param codes 编码数组
     * @return 流程分类列表
     */
    List<BpmCategoryDO> getCategoryListByCodes(Collection<String> codes);

    /**
     * 查询指定状态的流程分类列表
     *
     * @param status 状态
     * @return 流程分类列表
     */
    List<BpmCategoryDO> getCategoryListByStatus(Integer status);

    /**
     * 批量更新流程分类的排序：每个分类的 sort 值，从 0 开始递增
     *
     * @param ids 分类编号列表
     */
    void updateCategoryListSort(List<Long> ids);

}