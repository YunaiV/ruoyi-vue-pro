package cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * TMS 价格协议 DO
 *
 * @author 芋道源码
 */
@TableName("tms_price_agreement")
@KeySequence("tms_price_agreement_seq")
@Data
public class TmsPriceAgreementDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 协议编号
     */
    private String no;
    /**
     * 协议名称
     */
    private String name;
    /**
     * 协议方向
     *
     * 枚举 {@link TmsFeeDirectionEnum}
     */
    private Integer direction;
    /**
     * 往来对象编号
     *
     * 1. {@link TmsFeeDirectionEnum#RECEIVABLE} 时，关联 {@link TmsCustomerDO#getId()}
     * 2. {@link TmsFeeDirectionEnum#PAYABLE} 时，关联 {@link TmsCarrierDO#getId()}
     */
    private Long partnerId;
    /**
     * 生效开始日期
     */
    private LocalDate effectiveStartDate;
    /**
     * 生效结束日期
     */
    private LocalDate effectiveEndDate;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 默认大宗允耗率，单位：‰
     */
    private BigDecimal lossTolerance;
    /**
     * 备注
     */
    private String remark;

}
