package cn.iocoder.yudao.module.mes.service.md.item;

import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.type.MesMdItemTypeListReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.type.MesMdItemTypeSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemTypeDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * MES 物料产品分类 Service 接口
 *
 * @author 芋道源码
 */
public interface MesMdItemTypeService {

    /**
     * 新增物料产品分类
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createItemType(@Valid MesMdItemTypeSaveReqVO createReqVO);

    /**
     * 更新物料产品分类
     *
     * @param updateReqVO 更新信息
     */
    void updateItemType(@Valid MesMdItemTypeSaveReqVO updateReqVO);

    /**
     * 删除物料产品分类
     *
     * @param id 编号
     */
    void deleteItemType(Long id);

    /**
     * 校验物料产品分类存在
     *
     * @param id 编号
     */
    void validateItemTypeExists(Long id);

    /**
     * 校验物料产品分类存在且启用
     *
     * @param id 编号
     */
    void validateItemTypeExistsAndEnable(Long id);

    /**
     * 查询物料产品分类
     *
     * @param id 编号
     * @return 物料产品分类
     */
    MesMdItemTypeDO getItemType(Long id);

    /**
     * 查询符合条件的物料产品分类列表
     *
     * @param listReqVO 查询条件
     * @return 物料产品分类列表
     */
    List<MesMdItemTypeDO> getItemTypeList(MesMdItemTypeListReqVO listReqVO);

    /**
     * 按编号查询物料产品分类列表
     *
     * @param ids 编号数组
     * @return 物料产品分类列表
     */
    List<MesMdItemTypeDO> getItemTypeList(Collection<Long> ids);

    /**
     * 查询指定编号的物料产品分类 Map
     *
     * @param ids 编号数组
     * @return 物料产品分类 Map
     */
    default Map<Long, MesMdItemTypeDO> getItemTypeMap(Collection<Long> ids) {
        return convertMap(getItemTypeList(ids), MesMdItemTypeDO::getId);
    }

    /**
     * 查询指定分类的所有子分类列表（递归）
     *
     * @param parentId 父分类编号
     * @return 子分类列表
     */
    List<MesMdItemTypeDO> getChildItemTypeList(Long parentId);

}
