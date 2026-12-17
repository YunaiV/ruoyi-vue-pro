package cn.iocoder.yudao.module.pay.service.wallet;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.pay.controller.admin.wallet.vo.transaction.PayWalletTransactionPageReqVO;
import cn.iocoder.yudao.module.pay.controller.app.wallet.vo.transaction.AppPayWalletTransactionPageReqVO;
import cn.iocoder.yudao.module.pay.controller.app.wallet.vo.transaction.AppPayWalletTransactionSummaryRespVO;
import cn.iocoder.yudao.module.pay.dal.dataobject.wallet.PayWalletTransactionDO;
import cn.iocoder.yudao.module.pay.enums.wallet.PayWalletBizTypeEnum;
import cn.iocoder.yudao.module.pay.service.wallet.bo.WalletTransactionCreateReqBO;

import jakarta.validation.Valid;

import java.time.LocalDateTime;

/**
 * 钱包余额流水 Service 接口
 *
 * @author jason
 */
public interface PayWalletTransactionService {

    /**
     * 查询钱包流水分页
     *
     * @param userId 用户编号
     * @param userType 用户类型
     * @param pageReqVO 分页查询参数
     * @return 钱包流水分页
     */
    PageResult<PayWalletTransactionDO> getWalletTransactionPage(Long userId, Integer userType,
                                                                AppPayWalletTransactionPageReqVO pageReqVO);

    /**
     * 查询钱包流水分页
     *
     * @param pageReqVO 分页查询参数
     * @return 钱包流水分页
     */
    PageResult<PayWalletTransactionDO> getWalletTransactionPage(PayWalletTransactionPageReqVO pageReqVO);

    /**
     * 新增钱包流水
     *
     * @param bo 创建钱包流水 bo
     * @return 钱包流水
     */
    PayWalletTransactionDO createWalletTransaction(@Valid WalletTransactionCreateReqBO bo);

    /**
     * 按流水号查询钱包流水
     *
     * @param no 流水号
     * @return 钱包流水
     */
    PayWalletTransactionDO getWalletTransactionByNo(String no);

    /**
     * 按业务编号和业务类型查询钱包流水
     *
     * @param bizId 业务编号
     * @param type  业务类型
     * @return 钱包流水
     */
    PayWalletTransactionDO getWalletTransaction(String bizId, PayWalletBizTypeEnum type);

    /**
     * 按业务编号和业务类型查询钱包流水，并锁定（FOR UPDATE）
     *
     * 当前读：可以查询到其它事务已提交的钱包流水，不受 MySQL 可重复读下一致性视图的影响。
     * 注意：需要在事务中调用，锁持有到事务提交
     *
     * @param bizId 业务编号
     * @param type  业务类型
     * @return 钱包流水
     */
    PayWalletTransactionDO getWalletTransactionForUpdate(String bizId, PayWalletBizTypeEnum type);

    /**
     * 查询钱包流水统计
     *
     * @param userId 用户编号
     * @param userType 用户类型
     * @param createTime 时间段
     * @return 钱包流水统计
     */
    AppPayWalletTransactionSummaryRespVO getWalletTransactionSummary(Long userId, Integer userType,
                                                                     LocalDateTime[] createTime);

}
