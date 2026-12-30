package cn.iocoder.yudao.module.survey.service.statistics.bo;

import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import lombok.Data;

import java.util.List;

/**
 * 统计报告的全部聚合数据
 *
 * @author 芋道源码
 */
@Data
public class SurveyStatisticsReportRespBO {

    /**
     * 数据概览
     */
    private SurveyStatisticsOverviewRespVO overview;
    /**
     * 近 30 天的回收趋势，按日期升序
     */
    private List<SurveyStatisticsTrendRespVO> trends;
    /**
     * 分题统计，按题目顺序排列，已删除的题目在最后
     */
    private List<SurveyQuestionStatRespVO> questions;
    /**
     * 测评汇总；没有开启过测评时为空
     */
    private SurveyEvaluationStatRespVO evaluation;

}
