package cn.iocoder.yudao.module.tms.dal.dataobject.transit.receipt;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptPaperStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsReceiptStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * TMS 回单 DO
 *
 * @author 芋道源码
 */
@TableName(value = "tms_receipt", autoResultMap = true)
@KeySequence("tms_receipt_seq")
@Data
public class TmsReceiptDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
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
     * 回单状态
     *
     * 枚举 {@link TmsReceiptStatusEnum}
     */
    private Integer status;
    /**
     * 签收时间
     */
    private LocalDateTime signTime;
    /**
     * 签收人
     */
    private String signerName;
    /**
     * 回单照片
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> fileUrls;
    /**
     * 磅单照片
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> poundFileUrls;
    /**
     * 装货净重，单位：吨
     */
    private BigDecimal loadWeight;
    /**
     * 实收净重，单位：吨
     */
    private BigDecimal receiveWeight;
    /**
     * 允许损耗率，单位：‰
     */
    private BigDecimal lossTolerance;
    /**
     * 纸质状态
     *
     * 枚举 {@link TmsReceiptPaperStatusEnum}
     */
    private Integer paperStatus;
    /**
     * 快递公司
     */
    private String paperExpressCompany;
    /**
     * 快递单号
     */
    private String paperExpressNo;
    /**
     * 寄出时间
     */
    private LocalDateTime paperSendTime;
    /**
     * 纸质签收时间
     */
    private LocalDateTime paperReceiveTime;
    /**
     * 审核人
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long auditUserId;
    /**
     * 审核时间
     */
    private LocalDateTime auditTime;
    /**
     * 审核意见
     */
    private String auditRemark;
    /**
     * 备注
     */
    private String remark;

}
