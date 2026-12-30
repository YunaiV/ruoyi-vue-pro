package cn.iocoder.yudao.module.lms.service.study.bo;

import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import lombok.Data;

import java.util.List;

/**
 * 静默与风险学员 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsEnrollmentRiskRespBO {

    /**
     * 选课
     */
    private LmsEnrollmentDO enrollment;
    /**
     * 已静默天数；从最近学习时间起算，从未学习时从选课时间起算，最小为 0
     */
    private Integer inactiveDays;
    /**
     * 命中的风险类型列表，按已逾期、临期预警、静默未学排序
     *
     * 枚举 {@link cn.iocoder.yudao.module.lms.enums.study.LmsEnrollmentRiskTypeEnum}
     */
    private List<Integer> riskTypes;

}
