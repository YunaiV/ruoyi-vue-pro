package cn.iocoder.yudao.module.tms.service.md.capacity.bo;

import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * TMS 运力可派状态 BO
 *
 * @author 芋道源码
 */
@Data
public class TmsCapacityStateBO {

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
     * 禁派原因
     */
    private List<String> blocks = new ArrayList<>();
    /**
     * 提醒事项
     */
    private List<String> warns = new ArrayList<>();

    /**
     * 是否可派
     *
     * @return 没有禁派原因时可派
     */
    public boolean isDispatchable() {
        return blocks.isEmpty();
    }

    /**
     * 获得全部原因，禁派原因在前
     *
     * @return 原因列表
     */
    public List<String> getReasons() {
        List<String> reasons = new ArrayList<>(blocks);
        reasons.addAll(warns);
        return reasons;
    }

}
