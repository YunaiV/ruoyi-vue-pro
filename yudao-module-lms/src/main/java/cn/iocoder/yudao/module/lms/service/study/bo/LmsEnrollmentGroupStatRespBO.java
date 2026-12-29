package cn.iocoder.yudao.module.lms.service.study.bo;

import lombok.Data;

/**
 * 选课分组统计 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsEnrollmentGroupStatRespBO {

    /**
     * 分组编号
     *
     * 按部门统计时为部门编号，按课程统计时为课程编号
     */
    private Long groupId;
    /**
     * 选课人次
     */
    private Long total;
    /**
     * 完课人次
     */
    private Long finishTotal;

}
