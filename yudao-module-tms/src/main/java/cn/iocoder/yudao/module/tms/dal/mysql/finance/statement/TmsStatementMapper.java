package cn.iocoder.yudao.module.tms.dal.mysql.finance.statement;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.tms.controller.admin.finance.statement.vo.TmsStatementPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * TMS 对账单 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface TmsStatementMapper extends BaseMapperX<TmsStatementDO> {

    default PageResult<TmsStatementDO> selectPage(TmsStatementPageReqVO reqVO) {
        LocalDate[] period = reqVO.getPeriod();
        return selectPage(reqVO, new LambdaQueryWrapperX<TmsStatementDO>()
                .eqIfPresent(TmsStatementDO::getDirection, reqVO.getDirection())
                .eqIfPresent(TmsStatementDO::getPartyType, reqVO.getPartyType())
                .eqIfPresent(TmsStatementDO::getPartyId, reqVO.getPartyId())
                .likeIfPresent(TmsStatementDO::getNo, reqVO.getNo())
                .eqIfPresent(TmsStatementDO::getStatus, reqVO.getStatus())
                .eqIfPresent(TmsStatementDO::getSettlementStatus, reqVO.getSettlementStatus())
                .eqIfPresent(TmsStatementDO::getCustomerConfirmStatus, reqVO.getCustomerConfirmStatus())
                .geIfPresent(TmsStatementDO::getPeriodEnd, ArrayUtil.get(period, 0))
                .leIfPresent(TmsStatementDO::getPeriodStart, ArrayUtil.get(period, 1))
                .orderByDesc(TmsStatementDO::getId));
    }

    default PageResult<TmsStatementDO> selectPortalPage(PageParam pageParam, Long customerId, String no,
                                                        LocalDate monthStart, LocalDate monthEnd,
                                                        Integer customerConfirmStatus) {
        return selectPage(pageParam, new LambdaQueryWrapperX<TmsStatementDO>()
                .eq(TmsStatementDO::getDirection, TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .eq(TmsStatementDO::getPartyType, TmsPartyTypeEnum.CUSTOMER.getType())
                .eq(TmsStatementDO::getPartyId, customerId)
                .eq(TmsStatementDO::getStatus, TmsStatementStatusEnum.CONFIRMED.getStatus())
                .likeIfPresent(TmsStatementDO::getNo, no)
                .geIfPresent(TmsStatementDO::getPeriodEnd, monthStart)
                .leIfPresent(TmsStatementDO::getPeriodStart, monthEnd)
                .eqIfPresent(TmsStatementDO::getCustomerConfirmStatus, customerConfirmStatus)
                .in(TmsStatementDO::getCustomerConfirmStatus, TmsCustomerConfirmStatusEnum.CUSTOMER_VISIBLE_STATUSES)
                .orderByDesc(TmsStatementDO::getId));
    }

    default TmsStatementDO selectByNo(String no) {
        return selectOne(TmsStatementDO::getNo, no);
    }

    default TmsStatementDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(TmsStatementDO::getId, id);
    }

    default List<TmsStatementDO> selectListByNoLike(String no, int limit) {
        return selectListLimitN(new LambdaQueryWrapperX<TmsStatementDO>()
                .like(TmsStatementDO::getNo, no)
                .orderByDesc(TmsStatementDO::getId), limit);
    }

    default List<TmsStatementDO> selectListByDraft(Integer direction, Integer partyType, Collection<Long> partyIds) {
        return selectList(new LambdaQueryWrapperX<TmsStatementDO>()
                .eq(TmsStatementDO::getDirection, direction)
                .eq(TmsStatementDO::getPartyType, partyType)
                .in(TmsStatementDO::getPartyId, partyIds)
                .eq(TmsStatementDO::getStatus, TmsStatementStatusEnum.DRAFT.getStatus())
                .orderByAsc(TmsStatementDO::getId));
    }

    default List<TmsStatementDO> selectListByUnsettled(Integer direction, Integer partyType, Long partyId) {
        return selectList(new LambdaQueryWrapperX<TmsStatementDO>()
                .eq(TmsStatementDO::getDirection, direction)
                .eq(TmsStatementDO::getPartyType, partyType)
                .eq(TmsStatementDO::getPartyId, partyId)
                .eq(TmsStatementDO::getStatus, TmsStatementStatusEnum.CONFIRMED.getStatus())
                .in(TmsStatementDO::getSettlementStatus, TmsSettlementStatusEnum.UNSETTLED_STATUSES)
                .in(TmsStatementDO::getCustomerConfirmStatus, TmsCustomerConfirmStatusEnum.SETTLEABLE_STATUSES)
                .orderByAsc(TmsStatementDO::getPeriodEnd)
                .orderByAsc(TmsStatementDO::getId));
    }

    /**
     * 核销对账单，防止超额核销；结算状态需要先于已核销金额更新，MySQL 按从左到右的顺序取值
     *
     * @param id 编号
     * @param amount 核销金额，单位：分
     * @return 更新行数
     */
    default int updatePaidAmountIncr(Long id, Long amount) {
        return update(null, new LambdaUpdateWrapper<TmsStatementDO>()
                .eq(TmsStatementDO::getId, id)
                .eq(TmsStatementDO::getStatus, TmsStatementStatusEnum.CONFIRMED.getStatus())
                .in(TmsStatementDO::getCustomerConfirmStatus, TmsCustomerConfirmStatusEnum.SETTLEABLE_STATUSES)
                .apply("paid_amount + {0} <= net_amount", amount)
                .setSql("settlement_status = CASE WHEN paid_amount + {0} = net_amount THEN {1} ELSE {2} END", amount,
                        TmsSettlementStatusEnum.ALL.getStatus(), TmsSettlementStatusEnum.PART.getStatus())
                .setIncrBy(TmsStatementDO::getPaidAmount, amount));
    }

    /**
     * 回滚核销金额
     *
     * @param id 编号
     * @param amount 核销金额，单位：分
     * @return 更新行数
     */
    default int updatePaidAmountDecr(Long id, Long amount) {
        return update(null, new LambdaUpdateWrapper<TmsStatementDO>()
                .eq(TmsStatementDO::getId, id)
                .ge(TmsStatementDO::getPaidAmount, amount)
                .setSql("settlement_status = CASE WHEN paid_amount - {0} = 0 THEN {1} ELSE {2} END", amount,
                        TmsSettlementStatusEnum.NONE.getStatus(), TmsSettlementStatusEnum.PART.getStatus())
                .setDecrBy(TmsStatementDO::getPaidAmount, amount));
    }

    default int updateByIdAndStatus(Long id, Integer status, TmsStatementDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<TmsStatementDO>()
                .eq(TmsStatementDO::getId, id)
                .eq(TmsStatementDO::getStatus, status));
    }

    default int updateByIdAndCustomerConfirmStatus(Long id, Integer customerConfirmStatus, TmsStatementDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<TmsStatementDO>()
                .eq(TmsStatementDO::getId, id)
                .eq(TmsStatementDO::getCustomerConfirmStatus, customerConfirmStatus));
    }

    default int updateDraftByIdAndStatus(Long id, Integer status) {
        TmsStatementDO updateObj = new TmsStatementDO().setStatus(TmsStatementStatusEnum.DRAFT.getStatus())
                .setSettlementStatus(TmsSettlementStatusEnum.NONE.getStatus())
                .setCustomerConfirmStatus(TmsCustomerConfirmStatusEnum.NOT_SENT.getStatus());
        return update(updateObj, new LambdaUpdateWrapper<TmsStatementDO>()
                .eq(TmsStatementDO::getId, id)
                .eq(TmsStatementDO::getStatus, status)
                .set(TmsStatementDO::getConfirmUserId, null)
                .set(TmsStatementDO::getConfirmTime, null)
                .set(TmsStatementDO::getCustomerConfirmTime, null));
    }

    default Long selectUnpaidReceivableSumByCustomerId(Long customerId) {
        MPJLambdaWrapperX<TmsStatementDO> query = new MPJLambdaWrapperX<TmsStatementDO>()
                .eq(TmsStatementDO::getDirection, TmsFeeDirectionEnum.RECEIVABLE.getDirection())
                .eq(TmsStatementDO::getPartyType, TmsPartyTypeEnum.CUSTOMER.getType())
                .eq(TmsStatementDO::getPartyId, customerId);
        query.selectFunc("COALESCE(SUM(%s - %s), 0)",
                arg -> arg.accept(TmsStatementDO::getNetAmount, TmsStatementDO::getPaidAmount), "total");
        Map<String, Object> row = CollUtil.getFirst(selectMaps(query));
        return row == null ? 0L : ((Number) row.get("total")).longValue();
    }

}
