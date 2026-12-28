package cn.iocoder.yudao.module.tms.service.md.customer;

import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerAddressSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerAddressDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * TMS 货主常用地址 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsCustomerAddressService {

    /**
     * 创建常用地址
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createCustomerAddress(@Valid TmsCustomerAddressSaveReqVO createReqVO);

    /**
     * 更新常用地址
     *
     * @param updateReqVO 更新信息
     */
    void updateCustomerAddress(@Valid TmsCustomerAddressSaveReqVO updateReqVO);

    /**
     * 删除常用地址
     *
     * @param id 编号
     */
    void deleteCustomerAddress(Long id);

    /**
     * 删除货主的全部常用地址
     *
     * @param customerId 货主编号
     */
    void deleteCustomerAddressListByCustomerId(Long customerId);

    /**
     * 校验常用地址属于指定货主
     *
     * @param id 编号
     * @param customerId 货主编号
     * @return 常用地址
     */
    TmsCustomerAddressDO validateCustomerAddress(Long id, Long customerId);

    /**
     * 获得货主的常用地址列表，默认地址在前
     *
     * @param customerId 货主编号
     * @return 常用地址列表
     */
    List<TmsCustomerAddressDO> getCustomerAddressList(Long customerId);

}
