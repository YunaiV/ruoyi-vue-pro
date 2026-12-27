package cn.iocoder.yudao.module.tms.dal.dataobject.md.customer;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * TMS 货主 DO
 *
 * @author 芋道源码
 */
@TableName("tms_customer")
@KeySequence("tms_customer_seq")
@Data
public class TmsCustomerDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 货主编码
     */
    private String code;
    /**
     * 货主名称
     */
    private String name;
    /**
     * 简称
     */
    private String shortName;
    /**
     * 税号
     */
    private String taxNo;
    /**
     * 主联系人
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
     * 授信额度，单位：分
     */
    private Long creditLimit;
    /**
     * 负责业务员
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long principalUserId;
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
