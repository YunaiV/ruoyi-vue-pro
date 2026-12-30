package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.number.NumberUtils;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeBankRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.answer.ExamPortalExamStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;

/**
 * 考试中心工具类：我的考试、我的练习与我的收藏共用的 VO 拼装
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamPortalUtils {

    /**
     * 拼装考生的考试；收藏与热度由调用方填充
     *
     * @param respVO 待填充的考试 VO
     * @param exam 考试
     * @param candidate 考生
     * @param answers 考生的答卷列表
     * @return 填充后的考试 VO
     */
    public static <T extends ExamPortalExamRespVO> T buildExam(T respVO, ExamExaminationDO exam,
                                                               ExamCandidateDO candidate, List<ExamAnswerDO> answers) {
        Integer displayStatus = ExamAnswerUtils.getDisplayStatus(exam, candidate, answers);
        respVO.setId(exam.getId()).setName(exam.getName()).setStartTime(exam.getStartTime())
                .setEndTime(ExamAnswerUtils.getCandidateEndTime(exam, candidate))
                .setEntryEndTime(ExamAnswerUtils.getEntryEndTime(exam, candidate))
                .setDurationMinutes(ObjUtil.equal(exam.getDurationMinutes(), ExamExaminationDO.UNLIMITED)
                        ? ExamExaminationDO.UNLIMITED : exam.getDurationMinutes() + candidate.getExtraMinutes())
                .setFullScore(exam.getFullScore()).setPassScore(exam.getPassScore())
                .setAttemptCount(candidate.getAttemptCount())
                .setRemainingCount(ExamAnswerUtils.getRemainingCount(exam, candidate))
                .setPasswordRequired(StrUtil.isNotEmpty(exam.getAccessPassword())).setDisplayStatus(displayStatus)
                .setRankVisible(ExamAnswerUtils.isRankVisible(exam));
        if (ObjUtil.equal(displayStatus, ExamPortalExamStatusEnum.ANSWERING.getStatus())) {
            ExamAnswerDO answer = ExamAnswerUtils.getAnsweringAnswer(answers);
            respVO.setAnsweringAnswerId(answer.getId()).setDeadlineTime(answer.getDeadlineTime());
        }
        // 成绩公布后，返回及格状态与最终成绩，包含有效答卷已单份公布；违纪由管理员明确处理，未公布时也返回及格状态，但不返回成绩
        ExamAnswerDO validAnswer = findFirst(answers, answer -> ObjUtil.equal(answer.getId(), candidate.getValidAnswerId()));
        if (ExamAnswerUtils.isScoreVisible(exam)
                || (validAnswer != null && ExamAnswerUtils.isScoreVisible(exam, validAnswer))) {
            respVO.setPassStatus(candidate.getPassStatus()).setFinalScore(candidate.getFinalScore());
        } else if (ObjUtil.equal(candidate.getPassStatus(), ExamPassStatusEnum.VIOLATION.getStatus())) {
            respVO.setPassStatus(candidate.getPassStatus());
        }
        return respVO;
    }

    /**
     * 填充考试的收藏与热度
     *
     * @param exams 考试 VO 列表
     * @param favoriteExaminationIds 本人收藏的考试编号数组
     * @param attemptUserCountMap 考试编号与参考人数的映射
     * @param favoriteCountMap 考试编号与收藏人数的映射
     */
    public static void fillExamHeat(List<ExamPortalExamRespVO> exams, Collection<Long> favoriteExaminationIds,
                                    Map<Long, Long> attemptUserCountMap, Map<Long, Long> favoriteCountMap) {
        exams.forEach(exam -> exam.setFavorite(favoriteExaminationIds.contains(exam.getId()))
                .setAttemptUserCount(attemptUserCountMap.getOrDefault(exam.getId(), 0L))
                .setFavoriteCount(favoriteCountMap.getOrDefault(exam.getId(), 0L)));
    }

    /**
     * 拼装刷题的题库列表；收藏与热度由 {@link #fillPracticeBankHeat} 填充
     *
     * @param banks 题库列表
     * @param typeCountMap 题库编号与（题型与启用试题数的映射）的映射
     * @param practicedCountMap 题库编号与本人练习过的试题数的映射
     * @param resultCountMap 题库编号与（本人的判分结果与刷题次数的映射）的映射
     * @param wrongCountMap 题库编号与本人错题数的映射
     * @param favoriteQuestionCountMap 题库编号与本人收藏的启用试题数的映射
     * @param documentCountMap 题库编号与启用的参考资料数的映射
     * @return 题库 VO 列表
     */
    public static List<ExamPortalPracticeBankRespVO> buildPracticeBankList(List<ExamBankDO> banks,
                                                                           Map<Long, Map<Integer, Long>> typeCountMap,
                                                                           Map<Long, Long> practicedCountMap,
                                                                           Map<Long, Map<Integer, Long>> resultCountMap,
                                                                           Map<Long, Long> wrongCountMap,
                                                                           Map<Long, Long> favoriteQuestionCountMap,
                                                                           Map<Long, Long> documentCountMap) {
        return convertList(banks, bank -> {
            Map<Integer, Long> typeCounts = typeCountMap.getOrDefault(bank.getId(), Collections.emptyMap());
            return new ExamPortalPracticeBankRespVO().setId(bank.getId()).setName(bank.getName())
                    .setAllDept(CollUtil.isEmpty(bank.getPracticeDeptIds())
                            && CollUtil.isEmpty(bank.getPracticeUserIds()))
                    .setQuestionCount(typeCounts.values().stream().mapToLong(Long::longValue).sum())
                    .setTypeCounts(typeCounts)
                    .setDocumentCount(documentCountMap.getOrDefault(bank.getId(), 0L))
                    .setPracticedCount(practicedCountMap.getOrDefault(bank.getId(), 0L))
                    .setRightRate(getRightRate(resultCountMap.getOrDefault(bank.getId(), Collections.emptyMap())))
                    .setWrongCount(wrongCountMap.getOrDefault(bank.getId(), 0L))
                    .setFavoriteQuestionCount(favoriteQuestionCountMap.getOrDefault(bank.getId(), 0L));
        });
    }

    /**
     * 填充题库的收藏与热度
     *
     * @param banks 题库 VO 列表
     * @param favoriteBankIds 本人收藏的题库编号数组
     * @param practiceUserCountMap 题库编号与刷题人数的映射
     * @param favoriteCountMap 题库编号与收藏人数的映射
     */
    public static void fillPracticeBankHeat(List<ExamPortalPracticeBankRespVO> banks, Collection<Long> favoriteBankIds,
                                            Map<Long, Long> practiceUserCountMap, Map<Long, Long> favoriteCountMap) {
        banks.forEach(bank -> bank.setFavorite(favoriteBankIds.contains(bank.getId()))
                .setPracticeUserCount(practiceUserCountMap.getOrDefault(bank.getId(), 0L))
                .setFavoriteCount(favoriteCountMap.getOrDefault(bank.getId(), 0L)));
    }

    /**
     * 计算正确率；待自评的不参与计算
     */
    private static BigDecimal getRightRate(Map<Integer, Long> resultCounts) {
        long totalCount = resultCounts.entrySet().stream().filter(entry -> ObjUtil.notEqual(
                entry.getKey(), ExamAnswerResultEnum.NONE.getResult())).mapToLong(Map.Entry::getValue).sum();
        long rightCount = resultCounts.getOrDefault(ExamAnswerResultEnum.RIGHT.getResult(), 0L);
        return NumberUtils.percent(BigDecimal.valueOf(rightCount), BigDecimal.valueOf(totalCount), 1);
    }

}
