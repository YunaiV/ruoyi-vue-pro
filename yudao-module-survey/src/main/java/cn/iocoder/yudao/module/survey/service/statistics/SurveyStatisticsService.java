package cn.iocoder.yudao.module.survey.service.statistics;

import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeSummaryRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.home.vo.SurveyHomeTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyCrossStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyEvaluationStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyQuestionStatRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsCrossReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsExportWordReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsOverviewRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyStatisticsTrendRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.statistics.vo.SurveyTextStatRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.service.statistics.bo.SurveyStatisticsReportRespBO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.List;

/**
 * 问卷统计 Service 接口；除概览外，只统计有效答卷
 *
 * @author 芋道源码
 */
public interface SurveyStatisticsService {

    /**
     * 获得数据概览
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 数据概览
     */
    SurveyStatisticsOverviewRespVO getOverview(Long surveyId, Long userId);

    /**
     * 获得回收趋势，没有答卷的时间补零
     *
     * @param reqVO 查询条件
     * @param userId 用户编号
     * @return 趋势列表，按时间升序
     */
    List<SurveyStatisticsTrendRespVO> getTrendList(SurveyStatisticsTrendReqVO reqVO, Long userId);

    /**
     * 获得分题统计，列表类题目附带最近的作答内容
     *
     * @param surveyId 问卷编号
     * @param questionKeys 题目 Key 列表
     * @param channelCode 渠道码，为空时不限；匿名问卷不公开渠道分布，忽略该条件
     * @param userId 用户编号
     * @return 分题统计列表，顺序同 questionKeys
     */
    List<SurveyQuestionStatRespVO> getQuestionStatList(Long surveyId, Collection<String> questionKeys,
                                                       String channelCode, Long userId);

    /**
     * 获得提交后公开展示的投票结果，缓存 10 秒
     *
     * 不校验权限，由调用方保证问卷允许公开；不存在、不支持公开、关闭了公开统计的题目会被忽略
     *
     * @param surveyId 问卷编号
     * @param questionKeys 题目 Key 列表
     * @return 分题统计列表，顺序同 questionKeys
     */
    List<SurveyQuestionStatRespVO> getVoteStatList(Long surveyId, List<String> questionKeys);

    /**
     * 获得题目最近的作答内容
     *
     * @param surveyId 问卷编号
     * @param questionKey 题目 Key
     * @param columnKey 填空项、列或子题 Key，可为空
     * @param userId 用户编号
     * @return 作答内容列表，最多 20 条
     */
    List<SurveyTextStatRespVO> getTextStatList(Long surveyId, String questionKey, String columnKey, Long userId);

    /**
     * 获得交叉分析
     *
     * @param reqVO 查询条件
     * @param userId 用户编号
     * @return 交叉分析
     */
    SurveyCrossStatRespVO getCrossStat(SurveyStatisticsCrossReqVO reqVO, Long userId);

    /**
     * 获得测评汇总
     *
     * @param surveyId 问卷编号
     * @param userId 用户编号
     * @return 测评汇总
     */
    SurveyEvaluationStatRespVO getEvaluationStat(Long surveyId, Long userId);

    /**
     * 导出 Word 统计报告，包含概览、近 30 天趋势、测评汇总与全部题目的分题统计
     *
     * @param reqVO 导出条件
     * @param userId 用户编号
     * @return docx 文件内容
     */
    byte[] exportWordReport(@Valid SurveyStatisticsExportWordReqVO reqVO, Long userId);

    /**
     * 获得公开统计报表的聚合数据，不含已删除的题目，缓存 10 秒
     *
     * 不校验权限，由调用方保证问卷已开启公开统计报表；文本题仍包含原始作答，由调用方隐藏
     *
     * @param survey 问卷
     * @return 统计报告
     */
    SurveyStatisticsReportRespBO getPublicReport(SurveyDO survey);

    /**
     * 获得首页的概要数据，只统计用户负责或协作的问卷
     *
     * @param userId 用户编号
     * @return 概要数据
     */
    SurveyHomeSummaryRespVO getHomeSummary(Long userId);

    /**
     * 获得首页近期的回收趋势，包含今天；没有答卷的日期补 0
     *
     * @param days 天数
     * @param userId 用户编号
     * @return 回收趋势，按日期升序
     */
    List<SurveyHomeTrendRespVO> getHomeTrendList(int days, Long userId);

}
