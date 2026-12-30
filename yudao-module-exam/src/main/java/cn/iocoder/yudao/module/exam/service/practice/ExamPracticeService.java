package cn.iocoder.yudao.module.exam.service.practice;

import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeQuestionRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartRespVO;
import jakarta.validation.Valid;

import java.util.Collection;
import java.util.Map;

/**
 * 刷题 Service 接口
 *
 * @author 芋道源码
 */
public interface ExamPracticeService {

    /**
     * 查询用户在每个题库中，练习过的启用试题数；重复练习只计 1 次
     *
     * @param userId 用户编号
     * @return 题库编号与试题数的映射
     */
    Map<Long, Long> getPracticedQuestionCountMap(Long userId);

    /**
     * 查询用户在每个题库中，各判分结果的刷题次数
     *
     * @param userId 用户编号
     * @return 题库编号、判分结果与次数的映射
     */
    Map<Long, Map<Integer, Long>> getPracticeResultCountMap(Long userId);

    /**
     * 查询指定题库的刷题人数；同一用户多次刷题只计 1 人
     *
     * @param bankIds 题库编号数组
     * @return 题库编号与刷题人数的映射；没有人刷题的不返回
     */
    Map<Long, Long> getPracticeUserCountMapByBankIds(Collection<Long> bankIds);

    /**
     * 查询全部题库的刷题人数；同一用户多次刷题只计 1 人
     *
     * @return 题库编号与刷题人数的映射；没有人刷题的不返回
     */
    Map<Long, Long> getPracticeUserCountMap();

    /**
     * 开始刷题
     *
     * @param startReqVO 开始信息
     * @param userId 用户编号
     * @return 试题编号与开始位置
     */
    ExamPortalPracticeStartRespVO startPractice(@Valid ExamPortalPracticeStartReqVO startReqVO, Long userId);

    /**
     * 查询刷题的试题；只有背题模式包含答案与解析
     *
     * @param questionId 试题编号
     * @param mode 模式
     * @param userId 用户编号
     * @return 试题
     */
    ExamPortalPracticeQuestionRespVO getPracticeQuestion(Long questionId, Integer mode, Long userId);

    /**
     * 作答并判分；同一刷题分组中的试题只记录首次作答，重复提交时返回首次的结果
     *
     * @param answerReqVO 作答信息
     * @param userId 用户编号
     * @return 判分结果
     */
    ExamPortalPracticeAnswerRespVO answerPractice(@Valid ExamPortalPracticeAnswerReqVO answerReqVO, Long userId);

    /**
     * 简答题自评
     *
     * @param judgeReqVO 自评信息
     * @param userId 用户编号
     * @return 判分结果
     */
    ExamPortalPracticeAnswerRespVO selfJudgePractice(@Valid ExamPortalPracticeSelfJudgeReqVO judgeReqVO, Long userId);

}
