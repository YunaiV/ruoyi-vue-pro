package cn.iocoder.yudao.module.fms.dal.mysql.ledger;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.MPJLambdaWrapperX;
import cn.iocoder.yudao.module.fms.controller.admin.ledger.vo.FmsLedgerEntryVO;
import cn.iocoder.yudao.module.fms.dal.dataobject.config.FmsVoucherWordDO;
import cn.iocoder.yudao.module.fms.dal.dataobject.voucher.FmsVoucherDO;
import cn.iocoder.yudao.module.fms.dal.dataobject.voucher.FmsVoucherEntryDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

/**
 * FMS 账簿查询 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface FmsLedgerQueryMapper extends BaseMapperX<FmsVoucherEntryDO> {

    /**
     * 查询账套在指定时间之前的全部凭证分录，关联凭证和凭证字，按凭证日期、凭证号、分录顺序升序
     *
     * 只返回 {@link FmsLedgerEntryVO} 上投影的分录编号、凭证编号、科目编号、凭证日期、凭证号、凭证字名称、摘要、
     * 借贷金额、数量、单价、分录顺序、辅助核算组合编号和辅助核算项目，账簿各口径在内存里基于这份结果累加
     *
     * @param accountSetId 账套编号
     * @param endTime 结束时间（不含）
     * @return 凭证分录列表
     */
    default List<FmsLedgerEntryVO> selectEntryListByAccountSetIdAndVoucherTimeLt(Long accountSetId, LocalDateTime endTime) {
        return selectJoinList(FmsLedgerEntryVO.class,
                new MPJLambdaWrapperX<FmsVoucherEntryDO>()
                        .selectAs(FmsVoucherEntryDO::getId, FmsLedgerEntryVO::getEntryId)
                        .selectAs(FmsVoucherEntryDO::getVoucherId, FmsLedgerEntryVO::getVoucherId)
                        .selectAs(FmsVoucherEntryDO::getSubjectId, FmsLedgerEntryVO::getSubjectId)
                        .selectAs(FmsVoucherDO::getVoucherTime, FmsLedgerEntryVO::getVoucherTime)
                        .selectAs(FmsVoucherDO::getVoucherNumber, FmsLedgerEntryVO::getVoucherNumber)
                        .selectAs(FmsVoucherWordDO::getName, FmsLedgerEntryVO::getVoucherWordName)
                        .selectAs(FmsVoucherEntryDO::getDigest, FmsLedgerEntryVO::getDigest)
                        .selectAs(FmsVoucherEntryDO::getDebitAmount, FmsLedgerEntryVO::getDebitAmount)
                        .selectAs(FmsVoucherEntryDO::getCreditAmount, FmsLedgerEntryVO::getCreditAmount)
                        .selectAs(FmsVoucherEntryDO::getQuantity, FmsLedgerEntryVO::getQuantity)
                        .selectAs(FmsVoucherEntryDO::getUnitPrice, FmsLedgerEntryVO::getUnitPrice)
                        .selectAs(FmsVoucherEntryDO::getSort, FmsLedgerEntryVO::getSort)
                        .selectAs(FmsVoucherEntryDO::getAssistCombinationId,
                                FmsLedgerEntryVO::getAssistCombinationId)
                        .selectAs(FmsVoucherEntryDO::getAuxiliaries, FmsLedgerEntryVO::getAuxiliaries)
                        .eq(FmsVoucherEntryDO::getAccountSetId, accountSetId)
                        .lt(FmsVoucherDO::getVoucherTime, endTime)
                        .innerJoin(FmsVoucherDO.class, FmsVoucherDO::getId,
                                FmsVoucherEntryDO::getVoucherId)
                        .leftJoin(FmsVoucherWordDO.class, FmsVoucherWordDO::getId,
                                FmsVoucherDO::getVoucherWordId)
                        .orderByAsc(FmsVoucherDO::getVoucherTime)
                        .orderByAsc(FmsVoucherDO::getVoucherNumber)
                        .orderByAsc(FmsVoucherDO::getId)
                        .orderByAsc(FmsVoucherEntryDO::getSort)
                        .orderByAsc(FmsVoucherEntryDO::getId));
    }

}
