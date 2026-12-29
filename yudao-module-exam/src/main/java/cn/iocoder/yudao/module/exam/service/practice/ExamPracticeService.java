package cn.iocoder.yudao.module.exam.service.practice;

import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeAnswerRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeBankRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeQuestionRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeSelfJudgeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeStartRespVO;
import jakarta.validation.Valid;

import java.util.List;

// TODO @AI：“开始、取题、作答都需要校验题库对本人开放，不能只在题库列表过滤”这种不写在接口里噢。应该 service 实现类里噢；
/**
 * 刷题 Service 接口
 *
 * 开始、取题、作答都需要校验题库对本人开放，不能只在题库列表过滤
 *
 * @author 芋道源码
 */
public interface ExamPracticeService {

    /**
     * 查询对本人开放刷题的题库列表
     *
     * @param userId 用户编号
     * @return 题库列表
     */
    List<ExamPortalPracticeBankRespVO> getPracticeBankList(Long userId);

    /**
     * 开始刷题
     *
     * @param userId 用户编号
     * @param startReqVO 开始信息
     * @return 试题编号与开始位置
     */
    ExamPortalPracticeStartRespVO startPractice(Long userId, @Valid ExamPortalPracticeStartReqVO startReqVO);

    /**
     * 查询刷题的试题，不包含答案
     *
     * @param userId 用户编号
     * @param questionId 试题编号
     * @param mode 模式
     * @return 试题
     */
    ExamPortalPracticeQuestionRespVO getPracticeQuestion(Long userId, Long questionId, Integer mode);

    /**
     * 作答并判分；同一刷题分组中的试题只记录首次作答，重复提交时返回首次的结果
     *
     * @param userId 用户编号
     * @param answerReqVO 作答信息
     * @return 判分结果
     */
    ExamPortalPracticeAnswerRespVO answerPractice(Long userId, @Valid ExamPortalPracticeAnswerReqVO answerReqVO);

    /**
     * 简答题自评
     *
     * @param userId 用户编号
     * @param judgeReqVO 自评信息
     * @return 判分结果
     */
    ExamPortalPracticeAnswerRespVO selfJudgePractice(Long userId, @Valid ExamPortalPracticeSelfJudgeReqVO judgeReqVO);

}
