package cn.iocoder.yudao.module.tms.dal.dataobject.order;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement.TmsPriceAgreementDO;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.finance.TmsSettlementStatusEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsSettlementMethodEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsMeasureTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderSourceTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsOrderStatusEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsTransportModeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * TMS 运输订单 DO
 *
 * @author 芋道源码
 */
@TableName("tms_order")
@KeySequence("tms_order_seq")
@Data
public class TmsOrderDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 运输订单号
     */
    private String no;
    /**
     * 业务模式
     *
     * 枚举 {@link TmsTransportModeEnum}
     */
    private Integer transportMode;
    /**
     * 来源
     *
     * 枚举 {@link TmsOrderSourceTypeEnum}
     */
    private Integer sourceType;
    /**
     * 外部/客户委托单号
     */
    private String sourceNo;
    /**
     * 货主客户编号
     *
     * 关联 {@link TmsCustomerDO#getId()}
     */
    private Long customerId;
    /**
     * 货主名称
     *
     * 冗余 {@link TmsCustomerDO#getName()}
     */
    private String customerName;
    /**
     * 货物类型
     *
     * 字典 {@link DictTypeConstants#GOODS_TYPE}
     */
    private Integer goodsType;
    /**
     * 要求提货时间
     */
    private LocalDateTime requirePickupTime;
    /**
     * 要求送达时间
     */
    private LocalDateTime requireDeliveryTime;
    /**
     * 要求车型
     *
     * 枚举 {@link TmsVehicleTypeEnum}
     */
    private Integer requireVehicleType;
    /**
     * 货主可见备注
     */
    private String customerRemark;
    /**
     * 内部备注
     */
    private String remark;
    /**
     * 发货单位/人
     */
    private String senderName;
    /**
     * 发货联系人
     */
    private String senderContact;
    /**
     * 发货联系电话
     */
    private String senderMobile;
    /**
     * 发货省市区编号
     */
    private Integer senderAreaId;
    /**
     * 发货省市区名称
     *
     * 冗余 Area 的 name 字段
     */
    private String senderAreaName;
    /**
     * 发货详细地址
     */
    private String senderAddress;
    /**
     * 收货单位/人
     */
    private String receiverName;
    /**
     * 收货联系人
     */
    private String receiverContact;
    /**
     * 收货联系电话
     */
    private String receiverMobile;
    /**
     * 收货省市区编号
     */
    private Integer receiverAreaId;
    /**
     * 收货省市区名称
     *
     * 冗余 Area 的 name 字段
     */
    private String receiverAreaName;
    /**
     * 收货详细地址
     */
    private String receiverAddress;
    /**
     * 主计量维度
     *
     * 枚举 {@link TmsMeasureTypeEnum}
     */
    private Integer measureType;
    /**
     * 原计划总件数
     */
    private Integer plannedCount;
    /**
     * 原计划总重量，单位：吨
     */
    private BigDecimal plannedWeight;
    /**
     * 原计划总体积，单位：方
     */
    private BigDecimal plannedVolume;
    /**
     * 当前有效计划主计量
     */
    private BigDecimal plannedMeasure;
    /**
     * 已派主计量
     */
    private BigDecimal dispatchedMeasure;
    /**
     * 命中应收价格协议编号
     *
     * 关联 {@link TmsPriceAgreementDO#getId()}
     */
    private Long priceAgreementId;
    /**
     * 计划应收估价，单位：分
     */
    private Long receivableAmount;
    /**
     * 结算方式
     *
     * 枚举 {@link TmsSettlementMethodEnum}
     */
    private Integer settlementMethod;
    /**
     * 应收结算状态
     *
     * 枚举 {@link TmsSettlementStatusEnum}
     */
    private Integer settlementStatus;
    /**
     * 执行状态
     *
     * 枚举 {@link TmsOrderStatusEnum}
     */
    private Integer status;
    /**
     * 受理时间；货主自建待受理时为空
     */
    private LocalDateTime acceptTime;
    /**
     * 取消或结清余量原因
     */
    private String cancelReason;

}
