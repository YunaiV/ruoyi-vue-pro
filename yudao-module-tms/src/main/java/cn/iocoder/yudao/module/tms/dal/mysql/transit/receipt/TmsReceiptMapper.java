package cn.iocoder.yudao.module.tms.dal.mysql.transit.receipt;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.transit.receipt.vo.TmsReceiptPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt.TmsReceiptDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;

/**
 * TMS 回单 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsReceiptMapper extends BaseMapperX<TmsReceiptDO> {

    default PageResult<TmsReceiptDO> selectPage(TmsReceiptPageReqVO reqVO, Collection<Long> orderIds,
                                                Collection<Long> tripIds) {
        MPJLambdaWrapperX<TmsReceiptDO> query = new MPJLambdaWrapperX<TmsReceiptDO>()
                .selectAll(TmsReceiptDO.class)
                .inIfPresent(TmsReceiptDO::getOrderId, orderIds)
                .inIfPresent(TmsReceiptDO::getTripId, tripIds)
                .eqIfPresent(TmsReceiptDO::getStatus, reqVO.getStatus())
                .betweenIfPresent(TmsReceiptDO::getSignTime, reqVO.getSignTime())
                .orderByDesc(TmsReceiptDO::getId);
        query.apply(Boolean.TRUE.equals(reqVO.getLossOnly()), "t.receive_weight < t.load_weight");
        // 按货主过滤，关联订单
        if (reqVO.getCustomerId() != null) {
            query.innerJoin(TmsOrderDO.class, TmsOrderDO::getId, TmsReceiptDO::getOrderId)
                    .eq(TmsOrderDO::getCustomerId, reqVO.getCustomerId());
        }
        return selectJoinPage(reqVO, TmsReceiptDO.class, query);
    }

    default TmsReceiptDO selectByOrderIdAndTripId(Long orderId, Long tripId) {
        return selectOne(TmsReceiptDO::getOrderId, orderId, TmsReceiptDO::getTripId, tripId);
    }

    default int updateByIdAndStatuses(Long id, Collection<Integer> statuses, TmsReceiptDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<TmsReceiptDO>()
                .eq(TmsReceiptDO::getId, id)
                .in(TmsReceiptDO::getStatus, statuses));
    }

    default int updateUnauditedByIdAndStatus(Long id, Integer oldStatus, Integer status) {
        TmsReceiptDO updateObj = new TmsReceiptDO().setStatus(status);
        return update(updateObj, new LambdaUpdateWrapper<TmsReceiptDO>()
                .eq(TmsReceiptDO::getId, id)
                .eq(TmsReceiptDO::getStatus, oldStatus)
                .set(TmsReceiptDO::getAuditUserId, null)
                .set(TmsReceiptDO::getAuditTime, null)
                .set(TmsReceiptDO::getAuditRemark, null));
    }

    default Long selectCountByStatus(Integer status) {
        return selectCount(TmsReceiptDO::getStatus, status);
    }

}
