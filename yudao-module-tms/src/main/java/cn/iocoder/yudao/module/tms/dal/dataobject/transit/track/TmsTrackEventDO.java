package cn.iocoder.yudao.module.tms.dal.dataobject.transit.track;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip.TmsTripDO;
import cn.iocoder.yudao.module.tms.dal.dataobject.order.TmsOrderDO;
import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import cn.iocoder.yudao.module.tms.enums.transit.TmsTrackEventTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * TMS 在途节点 DO
 *
 * @author 芋道源码
 */
@TableName(value = "tms_track_event", autoResultMap = true)
@KeySequence("tms_track_event_seq")
@Data
public class TmsTrackEventDO extends TenantBaseDO {

    /**
     * 位置描述的最大长度
     */
    public static final int ADDRESS_MAX_LENGTH = 255;

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 车次编号
     *
     * 关联 {@link TmsTripDO#getId()}
     */
    private Long tripId;
    /**
     * 订单编号
     *
     * 关联 {@link TmsOrderDO#getId()}
     */
    private Long orderId;
    /**
     * 节点类型
     *
     * 枚举 {@link TmsTrackEventTypeEnum}
     */
    private Integer eventType;
    /**
     * 实际发生时间
     */
    private LocalDateTime eventTime;
    /**
     * 操作来源
     *
     * 枚举 {@link TmsExceptionReportSourceEnum}
     */
    private Integer operatorSource;
    /**
     * 经度
     */
    private BigDecimal longitude;
    /**
     * 纬度
     */
    private BigDecimal latitude;
    /**
     * 位置描述
     */
    private String address;
    /**
     * 现场照片
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> fileUrls;
    /**
     * 备注
     */
    private String remark;

}
