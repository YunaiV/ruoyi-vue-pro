package cn.iocoder.yudao.module.tms.dal.dataobject.dispatch.trip;

import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopStatusEnum;
import cn.iocoder.yudao.module.tms.enums.dispatch.TmsTripStopTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * TMS 派车单经停站 DO
 *
 * @author 芋道源码
 */
@TableName(value = "tms_trip_stop", autoResultMap = true)
@KeySequence("tms_trip_stop_seq")
@Data
public class TmsTripStopDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 派车单编号
     *
     * 关联 {@link TmsTripDO#getId()}
     */
    private Long tripId;
    /**
     * 站点顺序
     */
    private Integer sort;
    /**
     * 站点类型
     *
     * 枚举 {@link TmsTripStopTypeEnum}
     */
    private Integer type;
    /**
     * 状态
     *
     * 枚举 {@link TmsTripStopStatusEnum}
     */
    private Integer status;
    /**
     * 地区编号
     */
    private Integer areaId;
    /**
     * 详细地址
     */
    private String address;
    /**
     * 联系人
     */
    private String contactName;
    /**
     * 联系电话
     */
    private String contactMobile;
    /**
     * 计划到达时间
     */
    private LocalDateTime planArriveTime;
    /**
     * 实际到达时间
     */
    private LocalDateTime arriveTime;
    /**
     * 是否调度代操作到达
     */
    private Boolean arriveProxyStatus;
    /**
     * 到达打卡经度
     */
    private BigDecimal arriveLongitude;
    /**
     * 到达打卡纬度
     */
    private BigDecimal arriveLatitude;
    /**
     * 装卸完成时间
     */
    private LocalDateTime finishTime;
    /**
     * 是否调度代操作完成
     */
    private Boolean finishProxyStatus;
    /**
     * 装卸凭证地址
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> voucherUrls;
    /**
     * 备注
     */
    private String remark;

}
