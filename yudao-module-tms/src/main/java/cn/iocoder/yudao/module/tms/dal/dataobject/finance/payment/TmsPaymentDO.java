package cn.iocoder.yudao.module.tms.dal.dataobject.finance.payment;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.finance.TmsFeeDirectionEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsPaymentMethodEnum;
import cn.iocoder.yudao.module.tms.enums.finance.TmsPaymentStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsPartyTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * TMS 收付款单 DO
 *
 * @author 芋道源码
 */
@TableName(value = "tms_payment", autoResultMap = true)
@KeySequence("tms_payment_seq")
@Data
public class TmsPaymentDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 收付款单号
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
     * 金额，单位：分
     */
    private Long amount;
    /**
     * 收付方式
     *
     * 枚举 {@link TmsPaymentMethodEnum}
     */
    private Integer paymentMethod;
    /**
     * 银行流水号
     */
    private String bankFlowNo;
    /**
     * 收付时间
     */
    private LocalDateTime paymentTime;
    /**
     * 水单凭证地址
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> voucherUrls;
    /**
     * 状态
     *
     * 枚举 {@link TmsPaymentStatusEnum}
     */
    private Integer status;
    /**
     * 作废人
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long voidUserId;
    /**
     * 作废时间
     */
    private LocalDateTime voidTime;
    /**
     * 作废原因
     */
    private String voidReason;
    /**
     * 备注
     */
    private String remark;

}
