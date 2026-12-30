package cn.iocoder.yudao.module.tms.dal.mysql.order;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.dispatch.workbench.vo.TmsDispatchOrderPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.order.vo.TmsOrderPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * TMS 运输订单 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsOrderMapper extends BaseMapperX<TmsOrderDO> {

    default PageResult<TmsOrderDO> selectPage(TmsOrderPageReqVO reqVO) {
        MPJLambdaWrapperX<TmsOrderDO> query = new MPJLambdaWrapperX<TmsOrderDO>()
                .selectAll(TmsOrderDO.class)
                .eqIfPresent(TmsOrderDO::getStatus, reqVO.getStatus())
                .orderByDesc(TmsOrderDO::getId);
        appendPageCondition(query, reqVO);
        return selectJoinPage(reqVO, TmsOrderDO.class, query);
    }

    default Map<Integer, Long> selectCountGroupByStatus(TmsOrderPageReqVO reqVO) {
        MPJLambdaWrapperX<TmsOrderDO> query = new MPJLambdaWrapperX<TmsOrderDO>()
                .selectAs(TmsOrderDO::getStatus, "status")
                .selectCount(TmsOrderDO::getId, "total");
        appendPageCondition(query, reqVO);
        query.groupBy(TmsOrderDO::getStatus);
        return convertMap(selectMaps(query), row -> ((Number) row.get("status")).intValue(),
                row -> ((Number) row.get("total")).longValue());
    }

    static void appendPageCondition(MPJLambdaWrapperX<TmsOrderDO> query, TmsOrderPageReqVO reqVO) {
        String orderNo = reqVO.getOrderNo();
        query.eqIfPresent(TmsOrderDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(TmsOrderDO::getTransportMode, reqVO.getTransportMode())
                .eqIfPresent(TmsOrderDO::getSettlementStatus, reqVO.getSettlementStatus())
                .inIfPresent(TmsOrderDO::getId, reqVO.getIds())
                .betweenIfPresent(TmsOrderDO::getCreateTime, reqVO.getCreateTime());
        query.and(StrUtil.isNotEmpty(orderNo), item -> item.like(TmsOrderDO::getNo, orderNo)
                .or().like(TmsOrderDO::getSourceNo, orderNo));
    }

    default PageResult<TmsOrderDO> selectDispatchPage(TmsDispatchOrderPageReqVO reqVO, Collection<Integer> statuses,
                                                      Collection<Integer> senderAreaIds,
                                                      Collection<Integer> receiverAreaIds) {
        String orderNo = reqVO.getOrderNo();
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsOrderDO>()
                .in(TmsOrderDO::getStatus, statuses)
                .eqIfPresent(TmsOrderDO::getCustomerId, reqVO.getCustomerId())
                .eqIfPresent(TmsOrderDO::getTransportMode, reqVO.getTransportMode())
                .inIfPresent(TmsOrderDO::getSenderAreaId, senderAreaIds)
                .inIfPresent(TmsOrderDO::getReceiverAreaId, receiverAreaIds)
                .betweenIfPresent(TmsOrderDO::getRequirePickupTime, reqVO.getRequirePickupTime())
                .inIfPresent(TmsOrderDO::getId, reqVO.getIds())
                .and(StrUtil.isNotEmpty(orderNo), item -> item.like(TmsOrderDO::getNo, orderNo)
                        .or().like(TmsOrderDO::getSourceNo, orderNo))
                .orderByDesc(TmsOrderDO::getId));
    }

    default PageResult<TmsOrderDO> selectPortalPage(PageParam pageParam, Long customerId, String keyword,
                                                    String receiverName, LocalDateTime[] createTime,
                                                    Collection<Integer> statuses) {
        return selectPage(pageParam, new LambdaQueryWrapperX<TmsOrderDO>()
                .eq(TmsOrderDO::getCustomerId, customerId)
                .likeIfPresent(TmsOrderDO::getReceiverName, receiverName)
                .betweenIfPresent(TmsOrderDO::getCreateTime, createTime)
                .inIfPresent(TmsOrderDO::getStatus, statuses)
                .and(StrUtil.isNotEmpty(keyword), item -> item.like(TmsOrderDO::getNo, keyword)
                        .or().like(TmsOrderDO::getSourceNo, keyword))
                .orderByDesc(TmsOrderDO::getId));
    }

    default PageResult<TmsOrderDO> selectProfitPage(PageParam pageParam, String keyword, LocalDateTime startTime,
                                                    LocalDateTime endTime) {
        return selectPage(pageParam, new LambdaQueryWrapperX<TmsOrderDO>()
                .betweenIfPresent(TmsOrderDO::getCreateTime, startTime, endTime)
                .in(TmsOrderDO::getStatus, TmsOrderStatusEnum.ACCEPTED_STATUSES)
                .and(StrUtil.isNotEmpty(keyword), query -> query.like(TmsOrderDO::getNo, keyword)
                        .or().like(TmsOrderDO::getCustomerName, keyword))
                .orderByDesc(TmsOrderDO::getId));
    }

    default List<TmsOrderDO> selectProfitList(LocalDateTime startTime, LocalDateTime endTime,
                                              Collection<Long> customerIds) {
        return selectList(new LambdaQueryWrapperX<TmsOrderDO>()
                .betweenIfPresent(TmsOrderDO::getCreateTime, startTime, endTime)
                .inIfPresent(TmsOrderDO::getCustomerId, customerIds)
                .in(TmsOrderDO::getStatus, TmsOrderStatusEnum.ACCEPTED_STATUSES));
    }

    default TmsOrderDO selectByNo(String no) {
        return selectOne(TmsOrderDO::getNo, no);
    }

    default List<TmsOrderDO> selectListByIdsForUpdate(Collection<Long> ids) {
        return selectListForUpdate(new LambdaQueryWrapper<TmsOrderDO>()
                .in(TmsOrderDO::getId, ids).orderByAsc(TmsOrderDO::getId));
    }

    default List<TmsOrderDO> selectListByCustomerIdsAndSourceNos(Collection<Long> customerIds,
                                                                 Collection<String> sourceNos) {
        return selectList(new LambdaQueryWrapperX<TmsOrderDO>()
                .in(TmsOrderDO::getCustomerId, customerIds)
                .in(TmsOrderDO::getSourceNo, sourceNos)
                .in(TmsOrderDO::getStatus, TmsOrderStatusEnum.ACTIVE_STATUSES));
    }

    default List<TmsOrderDO> selectListByNoLike(String no, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<TmsOrderDO>()
                .like(TmsOrderDO::getNo, no)
                .orderByDesc(TmsOrderDO::getId), limit);
    }

    default int updateDispatchedMeasure(Long id, BigDecimal deltaMeasure) {
        return update(null, new LambdaUpdateWrapper<TmsOrderDO>()
                .eq(TmsOrderDO::getId, id)
                .apply("dispatched_measure + {0} >= 0 AND dispatched_measure + {0} <= planned_measure", deltaMeasure)
                .setIncrBy(TmsOrderDO::getDispatchedMeasure, deltaMeasure));
    }

    default int updateByIdAndStatus(Long id, Integer status, TmsOrderDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsOrderDO>()
                .eq(TmsOrderDO::getId, id)
                .eq(TmsOrderDO::getStatus, status));
    }

    default int updateForSaveByIdAndStatus(Long id, Integer status, TmsOrderDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsOrderDO>()
                .eq(TmsOrderDO::getId, id)
                .eq(TmsOrderDO::getStatus, status)
                .setNullIfAbsent(updateObj, TmsOrderDO::getSourceNo, TmsOrderDO::getGoodsType,
                        TmsOrderDO::getRequirePickupTime, TmsOrderDO::getRequireDeliveryTime,
                        TmsOrderDO::getRequireVehicleType, TmsOrderDO::getCustomerRemark, TmsOrderDO::getRemark,
                        TmsOrderDO::getSenderContact, TmsOrderDO::getReceiverContact,
                        TmsOrderDO::getPriceAgreementId));
    }

    default Long selectCountByCustomerId(Long customerId) {
        return selectCount(TmsOrderDO::getCustomerId, customerId);
    }

    default Long selectCountByStatuses(Collection<Integer> statuses) {
        return selectCount(new LambdaQueryWrapperX<TmsOrderDO>().in(TmsOrderDO::getStatus, statuses));
    }

    default Long selectAcceptedCountByAcceptTime(LocalDateTime beginTime) {
        return selectCount(new LambdaQueryWrapperX<TmsOrderDO>()
                .ge(TmsOrderDO::getAcceptTime, beginTime)
                .lt(TmsOrderDO::getAcceptTime, beginTime.plusDays(1))
                .in(TmsOrderDO::getStatus, TmsOrderStatusEnum.ACCEPTED_STATUSES));
    }

}
