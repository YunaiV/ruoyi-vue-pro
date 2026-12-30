package cn.iocoder.yudao.module.exam.util;

import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.exam.ExamPortalExamRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice.ExamPortalPracticeBankRespVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.enums.answer.ExamAnswerResultEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamPortalUtils} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamPortalUtilsTest {

    @Test
    public void testFillExamHeat() {
        // 准备参数：考试 1 已收藏，考试 2 没有热度
        List<ExamPortalExamRespVO> exams = Arrays.asList(
                new ExamPortalExamRespVO().setId(1L), new ExamPortalExamRespVO().setId(2L));

        // 调用
        ExamPortalUtils.fillExamHeat(exams, Collections.singletonList(1L),
                Collections.singletonMap(1L, 3L), Collections.singletonMap(1L, 2L));
        // 断言
        assertTrue(exams.get(0).getFavorite());
        assertEquals(3L, exams.get(0).getAttemptUserCount());
        assertEquals(2L, exams.get(0).getFavoriteCount());
        assertFalse(exams.get(1).getFavorite());
        assertEquals(0L, exams.get(1).getAttemptUserCount());
        assertEquals(0L, exams.get(1).getFavoriteCount());
    }

    @Test
    public void testBuildPracticeBankList() {
        // 准备参数：题库 1 全员开放，答对 3 次、答错 1 次、待自评 1 次；题库 2 指定人员开放，没有刷题
        List<ExamBankDO> banks = Arrays.asList(new ExamBankDO().setId(1L).setName("题库1"),
                new ExamBankDO().setId(2L).setName("题库2").setPracticeUserIds(Collections.singletonList(101L)));
        Map<Integer, Long> typeCounts = new HashMap<>();
        typeCounts.put(ExamQuestionTypeEnum.SINGLE.getType(), 4L);
        typeCounts.put(ExamQuestionTypeEnum.ESSAY.getType(), 1L);
        Map<Integer, Long> resultCounts = new HashMap<>();
        resultCounts.put(ExamAnswerResultEnum.RIGHT.getResult(), 3L);
        resultCounts.put(ExamAnswerResultEnum.WRONG.getResult(), 1L);
        resultCounts.put(ExamAnswerResultEnum.NONE.getResult(), 1L);

        // 调用
        List<ExamPortalPracticeBankRespVO> list = ExamPortalUtils.buildPracticeBankList(banks,
                Collections.singletonMap(1L, typeCounts), Collections.singletonMap(1L, 5L),
                Collections.singletonMap(1L, resultCounts), Collections.singletonMap(1L, 1L),
                Collections.singletonMap(1L, 2L), Collections.singletonMap(1L, 3L));
        ExamPortalUtils.fillPracticeBankHeat(list, Collections.singletonList(2L),
                Collections.singletonMap(1L, 6L), Collections.singletonMap(2L, 1L));
        // 断言：题库 1
        ExamPortalPracticeBankRespVO bank1 = list.get(0);
        assertTrue(bank1.getAllDept());
        assertEquals(5L, bank1.getQuestionCount());
        assertEquals(5L, bank1.getPracticedCount());
        assertEquals(0, new BigDecimal("75").compareTo(bank1.getRightRate()));
        assertEquals(1L, bank1.getWrongCount());
        assertEquals(2L, bank1.getFavoriteQuestionCount());
        assertEquals(3L, bank1.getDocumentCount());
        assertFalse(bank1.getFavorite());
        assertEquals(6L, bank1.getPracticeUserCount());
        assertEquals(0L, bank1.getFavoriteCount());
        // 断言：题库 2
        ExamPortalPracticeBankRespVO bank2 = list.get(1);
        assertFalse(bank2.getAllDept());
        assertEquals(0L, bank2.getQuestionCount());
        assertEquals(0L, bank2.getFavoriteQuestionCount());
        assertEquals(0L, bank2.getDocumentCount());
        assertTrue(bank2.getFavorite());
        assertEquals(0L, bank2.getPracticeUserCount());
        assertEquals(1L, bank2.getFavoriteCount());
    }

}
