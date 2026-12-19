package cn.iocoder.yudao.module.erp.dal.mysql.purchase;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.module.erp.dal.dataobject.purchase.ErpPurchaseOrderItemDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * ERP 采购订单项 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface ErpPurchaseOrderItemMapper extends BaseMapperX<ErpPurchaseOrderItemDO> {

    default List<ErpPurchaseOrderItemDO> selectListByOrderId(Long orderId) {
        return selectList(ErpPurchaseOrderItemDO::getOrderId, orderId);
    }

    default List<ErpPurchaseOrderItemDO> selectListByOrderIds(Collection<Long> orderIds) {
        return selectList(ErpPurchaseOrderItemDO::getOrderId, orderIds);
    }

    default int deleteListByOrderId(Long orderId) {
        return delete(ErpPurchaseOrderItemDO::getOrderId, orderId);
    }

    default int updateForSave(ErpPurchaseOrderItemDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<ErpPurchaseOrderItemDO>()
                .set(updateObj.getTaxPercent() == null, ErpPurchaseOrderItemDO::getTaxPercent, null)
                .set(updateObj.getTaxPrice() == null, ErpPurchaseOrderItemDO::getTaxPrice, null)
                .set(updateObj.getRemark() == null, ErpPurchaseOrderItemDO::getRemark, null)
                .eq(ErpPurchaseOrderItemDO::getId, updateObj.getId()));
    }

}