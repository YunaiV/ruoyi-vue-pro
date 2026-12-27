package cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * TMS 承运商 DO
 *
 * @author 芋道源码
 */
@TableName("tms_carrier")
@KeySequence("tms_carrier_seq")
@Data
public class TmsCarrierDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 承运商编码
     */
    private String code;
    /**
     * 承运商名称
     */
    private String name;
    /**
     * 类型
     *
     * 字典 {@link DictTypeConstants#CARRIER_TYPE}
     */
    private Integer carrierType;
    /**
     * 统一社会信用代码
     */
    private String taxNo;
    /**
     * 联系人
     */
    private String contactName;
    /**
     * 联系手机
     */
    private String contactMobile;
    /**
     * 默认结算方式
     *
     * 枚举 {@link TmsSettlementMethodEnum}
     */
    private Integer settlementMethod;
    /**
     * 账期天数
     */
    private Integer accountPeriodDays;
    /**
     * 收款户名
     */
    private String bankAccountName;
    /**
     * 开户行及支行
     */
    private String bankName;
    /**
     * 收款账号
     */
    private String bankAccount;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 备注
     */
    private String remark;

}
