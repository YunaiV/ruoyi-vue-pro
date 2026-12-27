package cn.iocoder.yudao.module.tms.dal.dataobject.finance.fee;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementItemDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception.TmsExceptionDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeTypeEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * TMS 费用流水 DO
 *
 * @author 芋道源码
 */
@TableName(value = "tms_fee", autoResultMap = true)
@KeySequence("tms_fee_seq")
@Data
public class TmsFeeDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 方向
     *
     * 枚举 {@link TmsFeeDirectionEnum}
     */
    private Integer direction;
    /**
     * 订单编号
     *
     * 关联 {@link TmsOrderDO#getId()}
     */
    private Long orderId;
    /**
     * 车次编号
     *
     * 关联 {@link TmsTripDO#getId()}
     */
    private Long tripId;
    /**
     * 往来方类型
     *
     * 枚举 {@link TmsPartyTypeEnum}
     */
    private Integer partyType;
    // TODO @AI：是不是写下，分情况写冗余噢？或者关联；写到agents md；其它也看看噢；
    /**
     * 往来方编号
     *
     * 按往来方类型，关联货主、承运商或司机的编号
     */
    private Long partyId;
    // TODO @AI：是不是写下，分情况写冗余噢？或者关联；写到agents md；其它也看看噢；
    /**
     * 往来方名称；保留原因：财务留档，不随档案改名变化
     *
     * 按往来方类型，冗余货主、承运商或司机的名称
     */
    private String partyName;
    /**
     * 费用类型
     *
     * 枚举 {@link TmsFeeTypeEnum}
     */
    private Integer feeType;
    /**
     * 来源
     *
     * 枚举 {@link TmsFeeSourceTypeEnum}
     */
    private Integer sourceType;
    /**
     * 来源单编号
     *
     * 异常来源时，关联 {@link TmsExceptionDO#getId()}
     */
    private Long sourceId;
    /**
     * 金额，单位：分
     */
    private Long amount;
    /**
     * 是否受电子回单核收闸门限制
     */
    private Boolean needReceiptStatus;
    /**
     * 命中协议明细编号
     *
     * 关联 {@link TmsPriceAgreementItemDO#getId()}
     */
    private Long priceAgreementItemId;
    /**
     * 协议单价，单位：分
     *
     * 冗余 {@link TmsPriceAgreementItemDO#getUnitPrice()}
     */
    private Long unitPrice;
    /**
     * 发生时间
     */
    private LocalDateTime occurTime;
    /**
     * 对账单编号
     *
     * 关联 {@link TmsStatementDO#getId()}
     */
    private Long statementId;
    /**
     * 凭证地址
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> voucherUrls;
    /**
     * 备注
     */
    private String remark;

}
