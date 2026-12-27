package cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee.TmsFeeDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementAdjustReasonEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementItemTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * TMS 对账单明细 DO
 *
 * @author 芋道源码
 */
@TableName("tms_statement_item")
@KeySequence("tms_statement_item_seq")
@Data
public class TmsStatementItemDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 对账单编号
     *
     * 关联 {@link TmsStatementDO#getId()}
     */
    private Long statementId;
    /**
     * 行类型
     *
     * 枚举 {@link TmsStatementItemTypeEnum}
     */
    private Integer itemType;
    /**
     * 费用编号
     *
     * 关联 {@link TmsFeeDO#getId()}
     */
    private Long feeId;
    /**
     * 金额，单位：分
     */
    private Long amount;
    /**
     * 调差原因
     *
     * 枚举 {@link TmsStatementAdjustReasonEnum}
     */
    private Integer adjustReason;
    /**
     * 说明
     */
    private String remark;

}
