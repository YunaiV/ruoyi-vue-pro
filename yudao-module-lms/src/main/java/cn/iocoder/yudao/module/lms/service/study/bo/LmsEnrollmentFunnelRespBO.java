package cn.iocoder.yudao.module.lms.service.study.bo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 完课转化漏斗 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsEnrollmentFunnelRespBO {

    /**
     * 有效选课总数，不含退课与试学
     */
    private Integer enrolledCount;
    /**
     * 已开课人数，即学习中与已完成
     */
    private Integer startedCount;
    /**
     * 进度过半人数，即进度不低于 50% 或已完成
     */
    private Integer halfFinishedCount;
    /**
     * 已完课人数
     */
    private Integer finishedCount;
    /**
     * 开课转化率，单位：%
     */
    private BigDecimal startRate;
    /**
     * 过半转化率，单位：%
     */
    private BigDecimal halfFinishRate;
    /**
     * 完课转化率，单位：%
     */
    private BigDecimal finishRate;
    /**
     * 静默未学人数
     */
    private Integer silentCount;
    /**
     * 已逾期人数
     */
    private Integer overdueCount;
    /**
     * 临期预警人数
     */
    private Integer expiringCount;
    /**
     * 风险总人数，命中任一风险类型的去重选课数
     */
    private Integer riskCount;
    /**
     * 生效的静默天数阈值
     */
    private Integer silentDays;
    /**
     * 单课程逐课时流失分布，按章节与课时顺序；未指定课程时为空列表
     */
    private List<LessonDropoff> lessonDropoffs;
    /**
     * 培训计划内逐课程完课分布，按计划课程顺序；未指定计划或指定课程时为空列表
     */
    private List<CourseDropoff> courseDropoffs;

    /**
     * 逐课时流失
     */
    @Data
    public static class LessonDropoff {

        /**
         * 课时编号
         */
        private Long lessonId;
        /**
         * 课时名称
         */
        private String lessonName;
        /**
         * 章节编号
         */
        private Long chapterId;
        /**
         * 开始学习人数
         */
        private Integer startedCount;
        /**
         * 完成人数
         */
        private Integer finishedCount;
        /**
         * 完成率，单位：%
         */
        private BigDecimal finishRate;
        /**
         * 流失人数；第 1 课时为有效选课总数减完成人数，后续为上一课时完成人数减本课时完成人数，最小为 0
         */
        private Integer dropoffCount;

    }

    /**
     * 计划内逐课程完课
     */
    @Data
    public static class CourseDropoff {

        /**
         * 课程编号
         */
        private Long courseId;
        /**
         * 是否必修
         */
        private Boolean required;
        /**
         * 有效选课数
         */
        private Integer enrolledCount;
        /**
         * 已开课人数
         */
        private Integer startedCount;
        /**
         * 已完课人数
         */
        private Integer finishedCount;
        /**
         * 完课率，单位：%
         */
        private BigDecimal finishRate;

    }

}
