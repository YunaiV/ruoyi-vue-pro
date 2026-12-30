package cn.iocoder.yudao.module.tms.service.md.cert.bo;

import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import lombok.Data;

import java.util.List;

/**
 * TMS 运力可派状态 Response BO
 *
 * @author 芋道源码
 */
@Data
public class TmsCapacityStateRespBO {

    /**
     * 证照状态
     *
     * 枚举 {@link TmsCertStateEnum}
     */
    private Integer certState;
    /**
     * 证照剩余天数，过期为负数
     */
    private Integer certRemainDays;
    /**
     * 禁派原因，为空时可派
     */
    private List<String> blocks;
    /**
     * 提醒事项
     */
    private List<String> warns;

}
