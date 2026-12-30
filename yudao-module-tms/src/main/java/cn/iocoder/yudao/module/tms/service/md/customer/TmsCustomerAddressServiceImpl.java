package cn.iocoder.yudao.module.tms.service.md.customer;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.tms.controller.admin.md.customer.vo.TmsCustomerAddressSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerAddressDO;
import cn.iocoder.yudao.module.tms.dal.mysql.md.customer.TmsCustomerAddressMapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.tms.enums.ErrorCodeConstants.*;

/**
 * TMS 货主常用地址 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class TmsCustomerAddressServiceImpl implements TmsCustomerAddressService {

    @Resource
    private TmsCustomerAddressMapper customerAddressMapper;

    @Resource
    private TmsCustomerService customerService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCustomerAddress(TmsCustomerAddressSaveReqVO createReqVO) {
        // 1. 校验货主
        customerService.validateCustomerExists(createReqVO.getCustomerId());

        // 2.1 取消旧的默认地址
        cancelOldDefaultAddress(createReqVO.getCustomerId(), createReqVO);
        // 2.2 插入常用地址
        TmsCustomerAddressDO address = BeanUtils.toBean(createReqVO, TmsCustomerAddressDO.class);
        customerAddressMapper.insert(address);
        return address.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCustomerAddress(TmsCustomerAddressSaveReqVO updateReqVO) {
        // 1. 校验存在，并且不允许更换货主
        TmsCustomerAddressDO address = validateCustomerAddress(updateReqVO.getId(), updateReqVO.getCustomerId());

        // 2.1 取消旧的默认地址
        cancelOldDefaultAddress(address.getCustomerId(), updateReqVO);
        // 2.2 更新常用地址
        TmsCustomerAddressDO updateObj = BeanUtils.toBean(updateReqVO, TmsCustomerAddressDO.class);
        customerAddressMapper.updateForSave(updateObj);
    }

    private void cancelOldDefaultAddress(Long customerId, TmsCustomerAddressSaveReqVO reqVO) {
        if (Boolean.TRUE.equals(reqVO.getDefaultStatus())) {
            customerAddressMapper.updateListDefaultStatusByCustomerIdAndType(customerId, reqVO.getAddressType(), false);
        }
    }

    @Override
    public void deleteCustomerAddress(Long id) {
        // 校验存在
        if (customerAddressMapper.selectById(id) == null) {
            throw exception(CUSTOMER_ADDRESS_NOT_EXISTS);
        }
        // 删除
        customerAddressMapper.deleteById(id);
    }

    @Override
    public void deleteCustomerAddressListByCustomerId(Long customerId) {
        customerAddressMapper.deleteListByCustomerId(customerId);
    }

    @Override
    public TmsCustomerAddressDO validateCustomerAddress(Long id, Long customerId) {
        TmsCustomerAddressDO address = customerAddressMapper.selectById(id);
        if (address == null || ObjUtil.notEqual(address.getCustomerId(), customerId)) {
            throw exception(CUSTOMER_ADDRESS_NOT_EXISTS);
        }
        return address;
    }

    @Override
    public List<TmsCustomerAddressDO> getCustomerAddressList(Long customerId) {
        return customerAddressMapper.selectListByCustomerId(customerId);
    }

}
