package cn.iocoder.yudao.module.tms.dal.dataobject.md.customer;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * TMS 货主常用地址 DO
 *
 * @author 芋道源码
 */
@TableName("tms_customer_address")
@KeySequence("tms_customer_address_seq")
@Data
public class TmsCustomerAddressDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 货主编号
     *
     * 关联 {@link TmsCustomerDO#getId()}
     */
    private Long customerId;
    /**
     * 类型
     *
     * 字典 {@link DictTypeConstants#CUSTOMER_ADDRESS_TYPE}
     */
    private Integer addressType;
    /**
     * 装卸点名称
     */
    private String siteName;
    /**
     * 联系人
     */
    private String contactName;
    /**
     * 联系手机
     */
    private String contactMobile;
    /**
     * 区县编号
     */
    private Integer areaId;
    /**
     * 详细地址
     */
    private String address;
    /**
     * 经度（GCJ-02）
     */
    private BigDecimal longitude;
    /**
     * 纬度（GCJ-02）
     */
    private BigDecimal latitude;
    /**
     * 是否默认
     */
    private Boolean defaultStatus;
    /**
     * 备注
     */
    private String remark;

}
