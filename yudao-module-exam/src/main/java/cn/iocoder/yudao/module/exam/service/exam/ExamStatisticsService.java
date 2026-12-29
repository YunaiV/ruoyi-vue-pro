package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamQuestionOptionStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;

/**
 * 考试监控与统计 Service 接口：都实时计算，没有统计表
 *
 * @author 芋道源码
 */
public interface ExamStatisticsService {

    /**
     * 查询在考监控的汇总
     *
     * @param examinationId 考试编号
     * @return 汇总
     */
    ExamMonitorSummaryRespVO getMonitorSummary(Long examinationId);

    /**
     * 查询考试的考情统计
     *
     * @param examinationId 考试编号
     * @return 考情统计
     */
    ExamStatisticsRespVO getExamStatistics(Long examinationId);

    /**
     * 查询考试中单题的选项分布
     *
     * @param examinationId 考试编号
     * @param questionId 试题编号
     * @return 选项分布
     */
    ExamQuestionOptionStatRespVO getQuestionOptionStat(Long examinationId, Long questionId);

}
