package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor.ExamMonitorSummaryRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamAnswerActivityRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamCheatEventRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamQuestionOptionStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamRankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScorePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamScoreRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics.ExamStatisticsRespVO;

/**
 * 考试监控与统计 Service 接口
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

    /**
     * 查询考试的答题活跃度：各时段的进场人数、交卷人数与作答题次
     *
     * @param examinationId 考试编号
     * @return 答题活跃度
     */
    ExamAnswerActivityRespVO getAnswerActivity(Long examinationId);

    /**
     * 查询考试的作弊与违纪事件分页，按发生时间倒序
     *
     * @param pageReqVO 分页查询
     * @return 事件分页；考生姓名、部门名称由调用方填充
     */
    PageResult<ExamCheatEventRespVO> getCheatEventPage(ExamCheatEventPageReqVO pageReqVO);

    /**
     * 查询考试成绩分页；不传考试编号时查询全部考试
     *
     * @param pageReqVO 分页查询
     * @return 成绩分页；考生姓名、部门名称由调用方填充
     */
    PageResult<ExamScoreRespVO> getScorePage(ExamScorePageReqVO pageReqVO);

    /**
     * 查询考试的成绩排名，包含全部参与排名的考生
     *
     * @param examinationId 考试编号
     * @return 成绩排名；考生姓名、部门名称由调用方填充
     */
    ExamRankRespVO getExamRank(Long examinationId);

    /**
     * 查询考生可见的成绩排名：排行榜只包含前 50 条，本人的名次按全部考生计算；考试是草稿、排名未公布时抛出业务异常
     *
     * @param examinationId 考试编号
     * @param userId 用户编号
     * @return 成绩排名；考生姓名、部门名称由调用方填充
     */
    ExamRankRespVO getExamRankByUserId(Long examinationId, Long userId);

}
