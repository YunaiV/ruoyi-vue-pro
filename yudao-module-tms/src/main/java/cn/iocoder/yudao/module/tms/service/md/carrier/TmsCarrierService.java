package cn.iocoder.yudao.module.tms.service.md.carrier;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.carrier.vo.TmsCarrierSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * TMS 承运商 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsCarrierService {

    /**
     * 创建承运商
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createCarrier(@Valid TmsCarrierSaveReqVO createReqVO);

    /**
     * 更新承运商，包含收款信息
     *
     * @param updateReqVO 更新信息
     */
    void updateCarrier(@Valid TmsCarrierSaveReqVO updateReqVO);

    /**
     * 更新承运商状态
     *
     * @param id 编号
     * @param status 状态
     */
    void updateCarrierStatus(Long id, Integer status);

    /**
     * 删除承运商
     *
     * @param id 编号
     */
    void deleteCarrier(Long id);

    /**
     * 校验承运商存在
     *
     * @param id 编号
     * @return 承运商
     */
    TmsCarrierDO validateCarrierExists(Long id);

    /**
     * 校验承运商存在并已启用
     *
     * @param id 编号
     * @return 承运商
     */
    TmsCarrierDO validateCarrierEnabled(Long id);

    /**
     * 获得承运商
     *
     * @param id 编号
     * @return 承运商
     */
    TmsCarrierDO getCarrier(Long id);

    /**
     * 获得承运商分页
     *
     * @param pageReqVO 分页查询
     * @return 承运商分页
     */
    PageResult<TmsCarrierDO> getCarrierPage(TmsCarrierPageReqVO pageReqVO);

    /**
     * 获得承运商列表
     *
     * @param status 状态，可为空
     * @return 承运商列表
     */
    List<TmsCarrierDO> getSimpleCarrierList(Integer status);

    /**
     * 获得承运商列表
     *
     * @param ids 编号数组
     * @return 承运商列表
     */
    List<TmsCarrierDO> getCarrierList(Collection<Long> ids);

    /**
     * 获得承运商 Map
     *
     * @param ids 编号数组
     * @return 承运商 Map，key 为编号
     */
    default Map<Long, TmsCarrierDO> getCarrierMap(Collection<Long> ids) {
        return convertMap(getCarrierList(ids), TmsCarrierDO::getId);
    }

}
