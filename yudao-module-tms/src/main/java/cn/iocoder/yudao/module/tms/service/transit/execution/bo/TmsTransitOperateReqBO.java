package cn.iocoder.yudao.module.tms.service.transit.execution.bo;

import cn.iocoder.yudao.module.tms.enums.transit.TmsExceptionReportSourceEnum;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * TMS 在途操作 Request BO
 *
 * 一次操作可能产生多个节点，例如签收时自动补登到达
 *
 * @author 芋道源码
 */
@Data
public class TmsTransitOperateReqBO {

    /**
     * 操作来源
     *
     * 枚举 {@link TmsExceptionReportSourceEnum}
     */
    private Integer operatorSource;
    /**
     * 发生时间
     */
    private LocalDateTime time;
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
     * 照片地址
     */
    private List<String> fileUrls;
    /**
     * 备注
     */
    private String remark;

}
