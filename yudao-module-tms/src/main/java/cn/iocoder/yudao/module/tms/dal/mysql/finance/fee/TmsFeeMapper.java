package cn.iocoder.yudao.module.tms.dal.mysql.finance.fee;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.finance.fee.vo.TmsFeeSummaryRespVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * TMS 费用流水 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsFeeMapper extends BaseMapperX<TmsFeeDO> {

    default PageResult<TmsFeeDO> selectPage(TmsFeePageReqVO reqVO, Collection<Long> orderIds,
                                            Collection<Long> tripIds) {
        MPJLambdaWrapperX<TmsFeeDO> query = new MPJLambdaWrapperX<TmsFeeDO>()
                .selectAll(TmsFeeDO.class)
                .orderByDesc(TmsFeeDO::getId);
        appendCondition(query, reqVO, orderIds, tripIds);
        return selectJoinPage(reqVO, TmsFeeDO.class, query);
    }

    default TmsFeeSummaryRespVO selectSummary(TmsFeePageReqVO reqVO, Collection<Long> orderIds,
                                              Collection<Long> tripIds) {
        MPJLambdaWrapperX<TmsFeeDO> query = new MPJLambdaWrapperX<TmsFeeDO>()
                .selectCount(TmsFeeDO::getId, "total");
        query.selectFunc("COALESCE(SUM(CASE WHEN %s > 0 THEN %s ELSE 0 END), 0)",
                        arg -> arg.accept(TmsFeeDO::getAmount, TmsFeeDO::getAmount), "positive_amount")
                .selectFunc("COALESCE(SUM(CASE WHEN %s < 0 THEN %s ELSE 0 END), 0)",
                        arg -> arg.accept(TmsFeeDO::getAmount, TmsFeeDO::getAmount), "deduct_amount");
        appendCondition(query, reqVO, orderIds, tripIds);
        Map<String, Object> row = CollUtil.getFirst(selectMaps(query));
        long positiveAmount = ((Number) row.get("positive_amount")).longValue();
        long deductAmount = ((Number) row.get("deduct_amount")).longValue();
        return new TmsFeeSummaryRespVO().setCount(((Number) row.get("total")).longValue())
                .setPositiveAmount(positiveAmount).setDeductAmount(deductAmount)
                .setNetAmount(positiveAmount + deductAmount);
    }

    static void appendCondition(MPJLambdaWrapperX<TmsFeeDO> query, TmsFeePageReqVO reqVO, Collection<Long> orderIds,
                                Collection<Long> tripIds) {
        query.eqIfPresent(TmsFeeDO::getDirection, reqVO.getDirection())
                .eqIfPresent(TmsFeeDO::getPartyType, reqVO.getPartyType())
                .eqIfPresent(TmsFeeDO::getPartyId, reqVO.getPartyId())
                .eqIfPresent(TmsFeeDO::getFeeType, reqVO.getFeeType())
                .eqIfPresent(TmsFeeDO::getSourceType, reqVO.getSourceType())
                .betweenIfPresent(TmsFeeDO::getOccurTime, reqVO.getOccurTime());
        query.in(orderIds != null, TmsFeeDO::getOrderId, orderIds)
                .in(tripIds != null, TmsFeeDO::getTripId, tripIds)
                .isNotNull(Boolean.TRUE.equals(reqVO.getBilled()), TmsFeeDO::getStatementId)
                .isNull(Boolean.FALSE.equals(reqVO.getBilled()), TmsFeeDO::getStatementId);
    }

    default List<TmsFeeDO> selectSharedListByTripIds(Collection<Long> tripIds) {
        return selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eq(TmsFeeDO::getDirection, TmsFeeDirectionEnum.PAYABLE.getDirection())
                .in(TmsFeeDO::getTripId, tripIds)
                .isNull(TmsFeeDO::getOrderId)
                .orderByAsc(TmsFeeDO::getId));
    }

    default List<TmsFeeDO> selectListByDirectionAndTripId(Integer direction, Long tripId) {
        return selectList(TmsFeeDO::getDirection, direction, TmsFeeDO::getTripId, tripId);
    }

    default List<TmsFeeDO> selectListByOrderIdAndSourceType(Long orderId, Integer sourceType) {
        return selectList(TmsFeeDO::getOrderId, orderId, TmsFeeDO::getSourceType, sourceType);
    }

    default List<TmsFeeDO> selectListByOrderIds(Collection<Long> orderIds, Integer direction) {
        return selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .in(TmsFeeDO::getOrderId, orderIds)
                .eqIfPresent(TmsFeeDO::getDirection, direction));
    }

    default List<TmsFeeDO> selectListByOrderIdsOrTripIds(Collection<Long> orderIds, Collection<Long> tripIds) {
        return selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .in(CollUtil.isNotEmpty(orderIds), TmsFeeDO::getOrderId, orderIds)
                .or().in(CollUtil.isNotEmpty(tripIds), TmsFeeDO::getTripId, tripIds));
    }

    default List<TmsFeeDO> selectListBySource(Integer sourceType, Collection<Long> sourceIds) {
        return selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eq(TmsFeeDO::getSourceType, sourceType)
                .in(TmsFeeDO::getSourceId, sourceIds)
                .orderByAsc(TmsFeeDO::getId));
    }

    default List<TmsFeeDO> selectUnbilledList(Integer direction, Integer partyType, Long partyId,
                                              LocalDateTime endTime) {
        return selectList(new LambdaQueryWrapperX<TmsFeeDO>()
                .eq(TmsFeeDO::getDirection, direction)
                .eq(TmsFeeDO::getPartyType, partyType)
                .eqIfPresent(TmsFeeDO::getPartyId, partyId)
                .le(TmsFeeDO::getOccurTime, endTime)
                .isNotNull(TmsFeeDO::getPartyId)
                .isNull(TmsFeeDO::getStatementId)
                .orderByAsc(TmsFeeDO::getOccurTime)
                .orderByAsc(TmsFeeDO::getId));
    }

    default int updateUnbilledById(TmsFeeDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<TmsFeeDO>()
                .eq(TmsFeeDO::getId, updateObj.getId())
                .isNull(TmsFeeDO::getStatementId));
    }

    default int updateUnbilledFreightById(TmsFeeDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapperX<TmsFeeDO>()
                .eq(TmsFeeDO::getId, updateObj.getId())
                .setNullIfAbsent(updateObj, TmsFeeDO::getUnitPrice, TmsFeeDO::getPriceAgreementItemId)
                .isNull(TmsFeeDO::getStatementId));
    }

    default int deleteUnbilledById(Long id) {
        return delete(new LambdaQueryWrapperX<TmsFeeDO>()
                .eq(TmsFeeDO::getId, id)
                .isNull(TmsFeeDO::getStatementId));
    }

    default int updateStatementIdByIdsIfAbsent(Collection<Long> ids, Long statementId) {
        TmsFeeDO updateObj = new TmsFeeDO().setStatementId(statementId);
        return update(updateObj, new LambdaUpdateWrapper<TmsFeeDO>()
                .in(TmsFeeDO::getId, ids)
                .isNull(TmsFeeDO::getStatementId));
    }

    default int updateStatementIdToNullByIdsAndStatementId(Collection<Long> ids, Long statementId) {
        return update(null, new LambdaUpdateWrapper<TmsFeeDO>()
                .in(TmsFeeDO::getId, ids)
                .eq(TmsFeeDO::getStatementId, statementId)
                .set(TmsFeeDO::getStatementId, null));
    }

    /**
     * 获得货主未入账的应收费用总额
     *
     * @param customerId 货主编号
     * @return 未入账应收总额，单位：分
     */
    default Long selectUnbilledReceivableSumByCustomerId(Long customerId) {
        MPJLambdaWrapperX<TmsFeeDO> query = new MPJLambdaWrapperX<TmsFeeDO>()
                .eq(TmsFeeDO::getDirection, TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .eq(TmsFeeDO::getPartyType, TmsPartyTypeEnum.CUSTOMER.getType())
                .eq(TmsFeeDO::getPartyId, customerId);
        query.isNull(TmsFeeDO::getStatementId)
                .selectFunc("COALESCE(SUM(%s), 0)", arg -> arg.accept(TmsFeeDO::getAmount), "total");
        Map<String, Object> row = CollUtil.getFirst(selectMaps(query));
        return row == null ? 0L : ((Number) row.get("total")).longValue();
    }

    default Long selectCountByParty(Integer partyType, Long partyId) {
        return selectCount(new LambdaQueryWrapperX<TmsFeeDO>()
                .eq(TmsFeeDO::getPartyType, partyType)
                .eq(TmsFeeDO::getPartyId, partyId));
    }

}
