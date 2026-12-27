package cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsCustomerConfirmStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsStatementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * TMS 对账单 DO
 *
 * @author 芋道源码
 */
@TableName("tms_statement")
@KeySequence("tms_statement_seq")
@Data
public class TmsStatementDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 对账单号
     */
    private String no;
    /**
     * 方向
     *
     * 枚举 {@link TmsFeeDirectionEnum}
     */
    private Integer direction;
    /**
     * 往来方类型
     *
     * 枚举 {@link TmsPartyTypeEnum}
     */
    private Integer partyType;
    /**
     * 往来方编号
     *
     * 按往来方类型，关联货主、承运商或司机的编号
     */
    private Long partyId;
    /**
     * 往来方名称；保留原因：财务留档，不随档案改名变化
     *
     * 按往来方类型，冗余货主、承运商或司机的名称
     */
    private String partyName;
    /**
     * 账期开始
     */
    private LocalDate periodStart;
    /**
     * 账期截止
     */
    private LocalDate periodEnd;
    /**
     * 到期日
     */
    private LocalDate dueDate;
    /**
     * 费用合计，单位：分
     */
    private Long feeAmount;
    /**
     * 调差合计，单位：分
     */
    private Long adjustAmount;
    /**
     * 净额，单位：分
     */
    private Long netAmount;
    /**
     * 已核销金额，单位：分
     */
    private Long paidAmount;
    /**
     * 账单状态
     *
     * 枚举 {@link TmsStatementStatusEnum}
     */
    private Integer status;
    /**
     * 结算状态
     *
     * 枚举 {@link TmsSettlementStatusEnum}
     */
    private Integer settlementStatus;
    /**
     * 确认人
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long confirmUserId;
    /**
     * 内部确认时间
     */
    private LocalDateTime confirmTime;
    /**
     * 版本号
     */
    private Integer version;
    /**
     * 货主确认状态
     *
     * 枚举 {@link TmsCustomerConfirmStatusEnum}
     */
    private Integer customerConfirmStatus;
    /**
     * 最近推送给货主的时间
     */
    private LocalDateTime sentTime;
    /**
     * 货主确认或财务代确认时间
     */
    private LocalDateTime customerConfirmTime;
    /**
     * 货主异议说明
     */
    private String disputeReason;
    /**
     * 货主提异议时间
     */
    private LocalDateTime disputeTime;
    /**
     * 财务凭证号
     */
    private String fmsVoucherNo;
    /**
     * 备注
     */
    private String remark;

}
