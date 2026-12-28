package cn.iocoder.yudao.module.tms.dal.mysql.md.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerAddressDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

/**
 * TMS 货主常用地址 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsCustomerAddressMapper extends BaseMapperX<TmsCustomerAddressDO> {

    default List<TmsCustomerAddressDO> selectListByCustomerId(Long customerId, Integer addressType) {
        return selectList(new LambdaQueryWrapperX<TmsCustomerAddressDO>()
                .eq(TmsCustomerAddressDO::getCustomerId, customerId)
                .eqIfPresent(TmsCustomerAddressDO::getAddressType, addressType)
                .orderByDesc(TmsCustomerAddressDO::getDefaultStatus)
                .orderByDesc(TmsCustomerAddressDO::getId));
    }

    default int updateListDefaultStatusByCustomerIdAndType(Long customerId, Integer addressType, Boolean defaultStatus) {
        return update(new LambdaUpdateWrapper<TmsCustomerAddressDO>()
                .eq(TmsCustomerAddressDO::getCustomerId, customerId)
                .eq(TmsCustomerAddressDO::getAddressType, addressType)
                .ne(TmsCustomerAddressDO::getDefaultStatus, defaultStatus)
                .set(TmsCustomerAddressDO::getDefaultStatus, defaultStatus));
    }

    default int updateForSave(TmsCustomerAddressDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsCustomerAddressDO>()
                .eq(TmsCustomerAddressDO::getId, updateObj.getId())
                .setNullIfAbsent(updateObj, TmsCustomerAddressDO::getSiteName, TmsCustomerAddressDO::getLongitude,
                        TmsCustomerAddressDO::getLatitude, TmsCustomerAddressDO::getRemark));
    }

    default int deleteListByCustomerId(Long customerId) {
        return delete(TmsCustomerAddressDO::getCustomerId, customerId);
    }

}
