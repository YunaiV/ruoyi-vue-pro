package cn.iocoder.yudao.module.fms.dal.mysql.voucher;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.fms.controller.admin.voucher.vo.FmsVoucherSubjectAmountVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.voucher.FmsVoucherEntryDO;
import cn.iocoder.yudao.module.fms.dal.dataobject.voucher.FmsVoucherDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * FMS 凭证分录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface FmsVoucherEntryMapper extends BaseMapperX<FmsVoucherEntryDO> {

    default List<FmsVoucherEntryDO> selectListByVoucherId(Long voucherId) {
        return selectList(new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .eq(FmsVoucherEntryDO::getVoucherId, voucherId)
                .orderByAsc(FmsVoucherEntryDO::getSort)
                .orderByAsc(FmsVoucherEntryDO::getId));
    }

    default List<FmsVoucherEntryDO> selectListByVoucherIds(Collection<Long> voucherIds) {
        return selectList(new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .in(FmsVoucherEntryDO::getVoucherId, voucherIds)
                .orderByAsc(FmsVoucherEntryDO::getVoucherId)
                .orderByAsc(FmsVoucherEntryDO::getSort)
                .orderByAsc(FmsVoucherEntryDO::getId));
    }

    default List<FmsVoucherEntryDO> selectListByAccountSetId(Long accountSetId) {
        return selectList(new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                .orderByAsc(FmsVoucherEntryDO::getId));
    }

    default List<FmsVoucherEntryDO> selectListByAccountSetIdAndSubjectId(Long accountSetId, Long subjectId) {
        return selectList(new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                .eq(FmsVoucherEntryDO::getSubjectId, subjectId)
                .orderByAsc(FmsVoucherEntryDO::getId));
    }

    /**
     * 按科目、摘要和分录金额范围查询命中的凭证分录，只查询凭证编号
     *
     * 返回的 DO 只有 voucherId 字段有值，调用方只能用它收集凭证编号
     */
    default List<FmsVoucherEntryDO> selectVoucherIdListByAccountSetIdAndCondition(Long accountSetId, Collection<Long> subjectIds, String digest,
                                                                BigDecimal minAmount, BigDecimal maxAmount) {
        LambdaQueryWrapperX<FmsVoucherEntryDO> query = new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                .inIfPresent(FmsVoucherEntryDO::getSubjectId, subjectIds)
                .likeIfPresent(FmsVoucherEntryDO::getDigest, digest);
        query.apply(minAmount != null, "(debit_amount + credit_amount) >= {0}", minAmount)
                .apply(maxAmount != null, "(debit_amount + credit_amount) <= {0}", maxAmount);
        query.select(FmsVoucherEntryDO::getVoucherId);
        return selectList(query);
    }

    default void deleteListByVoucherIds(Collection<Long> voucherIds) {
        delete(new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .in(FmsVoucherEntryDO::getVoucherId, voucherIds));
    }

    default Long selectCountByAccountSetIdAndSubjectIds(Long accountSetId, Collection<Long> subjectIds) {
        return selectCount(new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                .in(FmsVoucherEntryDO::getSubjectId, subjectIds));
    }

    /**
     * 统计指定科目下数量不为空且不为 0 的凭证分录数量
     */
    default Long selectCountByAccountSetIdAndSubjectIdsAndQuantityNotZero(Long accountSetId, Collection<Long> subjectIds) {
        return selectCount(new LambdaQueryWrapperX<FmsVoucherEntryDO>()
                .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                .in(FmsVoucherEntryDO::getSubjectId, subjectIds)
                .isNotNull(FmsVoucherEntryDO::getQuantity)
                .ne(FmsVoucherEntryDO::getQuantity, BigDecimal.ZERO));
    }

    default void updateListByAccountSetIdAndSubjectId(Long accountSetId, Long subjectId, FmsVoucherEntryDO updateObj) {
        update(updateObj, new LambdaUpdateWrapper<FmsVoucherEntryDO>()
                .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                .eq(FmsVoucherEntryDO::getSubjectId, subjectId));
    }

    /**
     * 按科目汇总凭证日期在 [beginTime, endTime) 内的分录借贷金额，可再按凭证字、凭证号范围筛选
     *
     * 只返回科目编号、借方金额合计、贷方金额合计
     */
    default List<FmsVoucherSubjectAmountVO> selectSubjectAmountListByAccountSetIdAndCondition(Long accountSetId,
                                                                    LocalDateTime beginTime, LocalDateTime endTime,
                                                                    Long voucherWordId, Integer minVoucherNumber, Integer maxVoucherNumber) {
        return selectJoinList(FmsVoucherSubjectAmountVO.class,
                new MPJLambdaWrapperX<FmsVoucherEntryDO>()
                        .selectAs(FmsVoucherEntryDO::getSubjectId,
                                FmsVoucherSubjectAmountVO::getSubjectId)
                        .selectSum(FmsVoucherEntryDO::getDebitAmount,
                                FmsVoucherSubjectAmountVO::getDebitAmount)
                        .selectSum(FmsVoucherEntryDO::getCreditAmount,
                                FmsVoucherSubjectAmountVO::getCreditAmount)
                        .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                        .eqIfPresent(FmsVoucherDO::getVoucherWordId, voucherWordId)
                        .geIfPresent(FmsVoucherDO::getVoucherNumber, minVoucherNumber)
                        .leIfPresent(FmsVoucherDO::getVoucherNumber, maxVoucherNumber)
                        .ge(FmsVoucherDO::getVoucherTime, beginTime)
                        .lt(FmsVoucherDO::getVoucherTime, endTime)
                        .innerJoin(FmsVoucherDO.class, FmsVoucherDO::getId,
                                FmsVoucherEntryDO::getVoucherId)
                        .groupBy(FmsVoucherEntryDO::getSubjectId)
                        .orderByAsc(FmsVoucherEntryDO::getSubjectId));
    }

    /**
     * 按科目汇总指定凭证的分录借贷金额
     *
     * 只返回科目编号、借方金额合计、贷方金额合计
     */
    default List<FmsVoucherSubjectAmountVO> selectSubjectAmountListByVoucherIds(Collection<Long> voucherIds) {
        return selectJoinList(FmsVoucherSubjectAmountVO.class,
                new MPJLambdaWrapperX<FmsVoucherEntryDO>()
                        .selectAs(FmsVoucherEntryDO::getSubjectId,
                                FmsVoucherSubjectAmountVO::getSubjectId)
                        .selectSum(FmsVoucherEntryDO::getDebitAmount,
                                FmsVoucherSubjectAmountVO::getDebitAmount)
                        .selectSum(FmsVoucherEntryDO::getCreditAmount,
                                FmsVoucherSubjectAmountVO::getCreditAmount)
                        .in(FmsVoucherEntryDO::getVoucherId, voucherIds)
                        .groupBy(FmsVoucherEntryDO::getSubjectId)
                        .orderByAsc(FmsVoucherEntryDO::getSubjectId));
    }

}
