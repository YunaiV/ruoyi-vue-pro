package cn.iocoder.yudao.module.exam.util;

import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamHomeUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamHomeUtilsTest {

    @Test
    public void testGetHotExamList() {
        // 准备参数：考试 1 ~ 7；考试 2、3 的参考人数相同，考试 6 只有收藏，考试 7 没有热度
        List<ExamExaminationDO> exams = new ArrayList<>();
        for (long id = 1; id <= 7; id++) {
            exams.add(new ExamExaminationDO().setId(id).setName("考试" + id));
        }
        Map<Long, Long> attemptUserCountMap = buildCountMap(1L, 1L, 2L, 5L, 3L, 5L, 4L, 9L, 5L, 2L);
        Map<Long, Long> favoriteCountMap = buildCountMap(2L, 1L, 3L, 4L, 6L, 8L);

        // 调用
        List<ExamHomeRespVO.HotExam> hotExams = ExamHomeUtils.getHotExamList(
                exams, attemptUserCountMap, favoriteCountMap, 5);
        // 断言：按参考人数、收藏人数倒序取前 5 场
        assertEquals(Arrays.asList(4L, 3L, 2L, 5L, 1L), convertList(hotExams, ExamHomeRespVO.HotExam::getId));
        assertEquals("考试4", hotExams.get(0).getName());
        assertEquals(9L, hotExams.get(0).getAttemptUserCount());
        assertEquals(0L, hotExams.get(0).getFavoriteCount());

        // 调用，并断言：不足 5 场时，只过滤没有热度的考试
        hotExams = ExamHomeUtils.getHotExamList(exams.subList(4, 7), attemptUserCountMap, favoriteCountMap, 5);
        assertEquals(Arrays.asList(5L, 6L), convertList(hotExams, ExamHomeRespVO.HotExam::getId));
    }

    @Test
    public void testGetHotExamList_empty() {
        // 调用，并断言：没有考试、没有热度
        assertTrue(ExamHomeUtils.getHotExamList(Collections.emptyList(), Collections.emptyMap(),
                Collections.emptyMap(), 5).isEmpty());
        assertTrue(ExamHomeUtils.getHotExamList(Collections.singletonList(new ExamExaminationDO().setId(1L)),
                Collections.emptyMap(), Collections.emptyMap(), 5).isEmpty());
    }

    @Test
    public void testGetHotBankList() {
        // 准备参数：题库 1 ~ 7；题库 2、3 的刷题人数相同，题库 6 只有收藏，题库 7 没有热度
        List<ExamBankDO> banks = new ArrayList<>();
        for (long id = 1; id <= 7; id++) {
            banks.add(new ExamBankDO().setId(id).setName("题库" + id));
        }
        Map<Long, Long> practiceUserCountMap = buildCountMap(1L, 1L, 2L, 5L, 3L, 5L, 4L, 9L, 5L, 2L);
        Map<Long, Long> favoriteCountMap = buildCountMap(2L, 1L, 3L, 4L, 6L, 8L);

        // 调用
        List<ExamHomeRespVO.HotBank> hotBanks = ExamHomeUtils.getHotBankList(
                banks, practiceUserCountMap, favoriteCountMap, 5);
        // 断言：按刷题人数、收藏人数倒序取前 5 个
        assertEquals(Arrays.asList(4L, 3L, 2L, 5L, 1L), convertList(hotBanks, ExamHomeRespVO.HotBank::getId));
        assertEquals(5L, hotBanks.get(1).getPracticeUserCount());
        assertEquals(4L, hotBanks.get(1).getFavoriteCount());

        // 调用，并断言：没有热度的题库不返回
        assertTrue(ExamHomeUtils.getHotBankList(banks.subList(6, 7), practiceUserCountMap, favoriteCountMap, 5).isEmpty());
    }

    /**
     * 构建编号与人数的映射；参数依次为编号、人数
     */
    private Map<Long, Long> buildCountMap(Long... values) {
        Map<Long, Long> countMap = new HashMap<>();
        for (int i = 0; i < values.length; i += 2) {
            countMap.put(values[i], values[i + 1]);
        }
        return countMap;
    }

}
