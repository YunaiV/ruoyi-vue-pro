package cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * TMS 收付款核销明细 DO
 *
 * @author 芋道源码
 */
@TableName("tms_payment_item")
@KeySequence("tms_payment_item_seq")
@Data
public class TmsPaymentItemDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 收付款单编号
     *
     * 关联 {@link TmsPaymentDO#getId()}
     */
    private Long paymentId;
    /**
     * 对账单编号
     *
     * 关联 {@link TmsStatementDO#getId()}
     */
    private Long statementId;
    /**
     * 核销金额，单位：分
     */
    private Long amount;

}
