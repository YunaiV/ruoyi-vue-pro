package cn.iocoder.yudao.module.tms.service.md.cert.bo;

import cn.iocoder.yudao.module.tms.enums.md.TmsCertStateEnum;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertTypeEnum;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * TMS 证照状态 Response BO
 *
 * 按检查日期实时计算，不落库
 *
 * @author 芋道源码
 */
@Data
public class TmsCertStateRespBO {

    /**
     * 最严重的证照状态
     *
     * 枚举 {@link TmsCertStateEnum}
     */
    private Integer state;
    /**
     * 剩余天数，过期为负数；长期有效或未录入时为空
     */
    private Integer remainDays;
    /**
     * 各类型证照的状态
     */
    private List<Item> items;

    /**
     * 单个类型的证照状态
     *
     * @author 芋道源码
     */
    @Data
    public static class Item {

        /**
         * 证照类型
         */
        private TmsCertTypeEnum type;
        /**
         * 证照状态
         *
         * 枚举 {@link TmsCertStateEnum}
         */
        private Integer state;
        /**
         * 证号
         */
        private String certificateNo;
        /**
         * 到期日期
         */
        private LocalDate expireDate;
        /**
         * 剩余天数，过期为负数；长期有效或未录入时为空
         */
        private Integer remainDays;

    }

}
