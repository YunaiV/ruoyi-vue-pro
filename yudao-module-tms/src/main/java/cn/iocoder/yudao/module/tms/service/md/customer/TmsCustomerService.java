package cn.iocoder.yudao.module.tms.service.md.customer;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * TMS 货主 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsCustomerService {

    /**
     * 创建货主
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createCustomer(@Valid TmsCustomerSaveReqVO createReqVO);

    /**
     * 更新货主
     *
     * @param updateReqVO 更新信息
     */
    void updateCustomer(@Valid TmsCustomerSaveReqVO updateReqVO);

    /**
     * 更新货主状态
     *
     * @param id 编号
     * @param status 状态
     */
    void updateCustomerStatus(Long id, Integer status);

    /**
     * 删除货主
     *
     * @param id 编号
     */
    void deleteCustomer(Long id);

    /**
     * 校验货主存在
     *
     * @param id 编号
     * @return 货主
     */
    TmsCustomerDO validateCustomerExists(Long id);

    /**
     * 校验货主存在并且已启用
     *
     * @param id 编号
     * @return 货主
     */
    TmsCustomerDO validateCustomerEnabled(Long id);

    /**
     * 获得货主
     *
     * @param id 编号
     * @return 货主
     */
    TmsCustomerDO getCustomer(Long id);

    /**
     * 获得货主分页
     *
     * @param pageReqVO 分页查询
     * @return 货主分页
     */
    PageResult<TmsCustomerDO> getCustomerPage(TmsCustomerPageReqVO pageReqVO);

    /**
     * 获得货主列表
     *
     * @param status 状态，可为空
     * @return 货主列表
     */
    List<TmsCustomerDO> getSimpleCustomerList(Integer status);

    /**
     * 获得货主列表
     *
     * @param ids 编号数组
     * @return 货主列表
     */
    List<TmsCustomerDO> getCustomerList(Collection<Long> ids);

    /**
     * 按编码获得货主列表
     *
     * @param codes 编码数组
     * @return 货主列表
     */
    List<TmsCustomerDO> getCustomerListByCodes(Collection<String> codes);

    /**
     * 按编码获得货主 Map
     *
     * @param codes 编码数组
     * @return 货主 Map，key 为编码
     */
    default Map<String, TmsCustomerDO> getCustomerMapByCodes(Collection<String> codes) {
        return convertMap(getCustomerListByCodes(codes), TmsCustomerDO::getCode);
    }

    /**
     * 获得货主 Map
     *
     * @param ids 编号数组
     * @return 货主 Map，key 为编号
     */
    default Map<Long, TmsCustomerDO> getCustomerMap(Collection<Long> ids) {
        return convertMap(getCustomerList(ids), TmsCustomerDO::getId);
    }

}
