package cn.iocoder.yudao.module.tms.dal.dataobject.transit.exception;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.carrier.TmsCarrierDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.customer.TmsCustomerDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.driver.TmsDriverDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionLiableTypeEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionStatusEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * TMS 异常理赔 DO
 *
 * @author 芋道源码
 */
@TableName(value = "tms_exception", autoResultMap = true)
@KeySequence("tms_exception_seq")
@Data
public class TmsExceptionDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 异常单号
     */
    private String no;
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
     * 异常类型
     *
     * 枚举 {@link TmsExceptionTypeEnum}
     */
    private Integer type;
    /**
     * 发生时间
     */
    private LocalDateTime occurTime;
    /**
     * 异常描述
     */
    private String description;
    /**
     * 现场照片
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> fileUrls;
    /**
     * 上报来源
     *
     * 枚举 {@link TmsExceptionReportSourceEnum}
     */
    private Integer reportSource;
    /**
     * 状态
     *
     * 枚举 {@link TmsExceptionStatusEnum}
     */
    private Integer status;
    /**
     * 责任方类型
     *
     * 枚举 {@link TmsExceptionLiableTypeEnum}
     */
    private Integer liableType;
    /**
     * 责任方编号
     *
     * 1. {@link TmsExceptionLiableTypeEnum#CUSTOMER} 时，关联 {@link TmsCustomerDO#getId()}
     * 2. {@link TmsExceptionLiableTypeEnum#CARRIER} 时，关联 {@link TmsCarrierDO#getId()}
     * 3. {@link TmsExceptionLiableTypeEnum#DRIVER} 时，关联 {@link TmsDriverDO#getId()}
     */
    private Long liableId;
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

}
