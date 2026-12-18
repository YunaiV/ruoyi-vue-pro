package cn.iocoder.yudao.module.erp.dal.mysql.sale;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.sale.ErpSaleOrderItemDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * ERP 销售订单项 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpSaleOrderItemMapper extends BaseMapperX<ErpSaleOrderItemDO> {

    default List<ErpSaleOrderItemDO> selectListByOrderId(Long orderId) {
        return selectList(ErpSaleOrderItemDO::getOrderId, orderId);
    }

    default List<ErpSaleOrderItemDO> selectListByOrderIds(Collection<Long> orderIds) {
        return selectList(ErpSaleOrderItemDO::getOrderId, orderIds);
    }

    default int deleteListByOrderId(Long orderId) {
        return delete(ErpSaleOrderItemDO::getOrderId, orderId);
    }

    default int updateForSave(ErpSaleOrderItemDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ErpSaleOrderItemDO>()
                .set(updateObj.getProductPrice() == null, ErpSaleOrderItemDO::getProductPrice, null)
                .set(updateObj.getTotalPrice() == null, ErpSaleOrderItemDO::getTotalPrice, null)
                .set(updateObj.getTaxPercent() == null, ErpSaleOrderItemDO::getTaxPercent, null)
                .set(updateObj.getTaxPrice() == null, ErpSaleOrderItemDO::getTaxPrice, null)
                .set(updateObj.getRemark() == null, ErpSaleOrderItemDO::getRemark, null)
                .eq(ErpSaleOrderItemDO::getId, updateObj.getId()));
    }

}