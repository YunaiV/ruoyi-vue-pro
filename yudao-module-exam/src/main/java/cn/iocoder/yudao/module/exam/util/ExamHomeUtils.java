package cn.iocoder.yudao.module.exam.util;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;

/**
 * 考试首页工具类：热门考试、热门题库的排行计算
 *
 * @author 芋道源码
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ExamHomeUtils {

    /**
     * 计算热门考试：按参考人数、收藏人数依次倒序；没有人参考且没有人收藏的不返回
     *
     * @param exams 考试列表
     * @param attemptUserCountMap 考试编号与参考人数的映射
     * @param favoriteCountMap 考试编号与收藏人数的映射
     * @param limit 最大数量
     * @return 热门考试列表
     */
    public static List<ExamHomeRespVO.HotExam> getHotExamList(List<ExamExaminationDO> exams,
                                                              Map<Long, Long> attemptUserCountMap,
                                                              Map<Long, Long> favoriteCountMap, int limit) {
        List<ExamHomeRespVO.HotExam> hotExams = filterList(convertList(exams, exam -> new ExamHomeRespVO.HotExam()
                        .setId(exam.getId()).setName(exam.getName())
                        .setAttemptUserCount(attemptUserCountMap.getOrDefault(exam.getId(), 0L))
                        .setFavoriteCount(favoriteCountMap.getOrDefault(exam.getId(), 0L))),
                exam -> exam.getAttemptUserCount() > 0 || exam.getFavoriteCount() > 0);
        hotExams.sort(Comparator.comparing(ExamHomeRespVO.HotExam::getAttemptUserCount, Comparator.reverseOrder())
                .thenComparing(ExamHomeRespVO.HotExam::getFavoriteCount, Comparator.reverseOrder()));
        return CollUtil.sub(hotExams, 0, limit);
    }

    /**
     * 计算热门题库：按刷题人数、收藏人数依次倒序；没有人刷题且没有人收藏的不返回
     *
     * @param banks 题库列表
     * @param practiceUserCountMap 题库编号与刷题人数的映射
     * @param favoriteCountMap 题库编号与收藏人数的映射
     * @param limit 最大数量
     * @return 热门题库列表
     */
    public static List<ExamHomeRespVO.HotBank> getHotBankList(List<ExamBankDO> banks,
                                                              Map<Long, Long> practiceUserCountMap,
                                                              Map<Long, Long> favoriteCountMap, int limit) {
        List<ExamHomeRespVO.HotBank> hotBanks = filterList(convertList(banks, bank -> new ExamHomeRespVO.HotBank()
                        .setId(bank.getId()).setName(bank.getName())
                        .setPracticeUserCount(practiceUserCountMap.getOrDefault(bank.getId(), 0L))
                        .setFavoriteCount(favoriteCountMap.getOrDefault(bank.getId(), 0L))),
                bank -> bank.getPracticeUserCount() > 0 || bank.getFavoriteCount() > 0);
        hotBanks.sort(Comparator.comparing(ExamHomeRespVO.HotBank::getPracticeUserCount, Comparator.reverseOrder())
                .thenComparing(ExamHomeRespVO.HotBank::getFavoriteCount, Comparator.reverseOrder()));
        return CollUtil.sub(hotBanks, 0, limit);
    }

}
