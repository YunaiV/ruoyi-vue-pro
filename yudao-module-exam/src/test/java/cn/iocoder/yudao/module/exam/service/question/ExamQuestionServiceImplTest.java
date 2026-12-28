package cn.iocoder.yudao.module.exam.service.question;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportItemRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionImportRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionStatRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionTextImportReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.question.vo.ExamQuestionUpdateBankReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.practice.ExamUserQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.category.ExamCategoryMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.practice.ExamUserQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionDifficultyEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.BaseExamServiceTest;
import jakarta.annotation.Resource;
import org.apache.fesod.sheet.FesodSheet;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamQuestionServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
public class ExamQuestionServiceImplTest extends BaseExamServiceTest {

    /**
     * 合法的文本：单选题的选项包含尖括号，判断题使用中文答案
     */
    private static final String TEXT = "1. [单选] 泛型列表是\nA. List<String>\nB. Map<K, V>\n答案：A\n\n"
            + "2. [判断] 电气火灾可以直接用水扑救\n答案：错";

    @Resource
    private ExamQuestionServiceImpl questionService;

    @Resource
    private ExamCategoryMapper categoryMapper;
    @Resource
    private ExamUserQuestionMapper userQuestionMapper;

    @Test
    public void testCreateQuestion_success() {
        // 准备参数
        Long bankId = createBank("新增题库", false);
        Long knowledgeId = createKnowledge("灭火器材", 0L, CommonStatusEnum.ENABLE.getStatus());
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(bankId).setKnowledgeId(knowledgeId);

        // 调用
        Long questionId = questionService.createQuestion(reqVO);
        // 断言
        ExamQuestionDO question = questionMapper.selectById(questionId);
        assertNotNull(question);
        assertEquals(bankId, question.getBankId());
        assertEquals(knowledgeId, question.getKnowledgeId());
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), question.getType());
        assertEquals("119", question.getOptions().get(1).getContent());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testCreateQuestion_bankDisabled() {
        // mock 数据
        Long bankId = createDisabledBank("停用题库");

        // 调用，并断言异常
        assertServiceException(() -> questionService.createQuestion(buildSingleReqVO(bankId)),
                BANK_DISABLED, "停用题库");
    }

    @Test
    public void testCreateQuestion_knowledgeDisabled() {
        // mock 数据
        Long knowledgeId = createKnowledge("停用知识点", 0L, CommonStatusEnum.DISABLE.getStatus());

        // 调用，并断言异常
        assertServiceException(() -> questionService.createQuestion(
                buildSingleReqVO(single.getBankId()).setKnowledgeId(knowledgeId)), CATEGORY_DISABLED, "停用知识点");
    }

    @Test
    public void testUpdateQuestion_success() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setId(single.getId())
                .setStem("修改后的题干").setDifficulty(ExamQuestionDifficultyEnum.HARD.getDifficulty());

        // 调用
        questionService.updateQuestion(reqVO);
        // 断言
        ExamQuestionDO question = questionMapper.selectById(single.getId());
        assertEquals("修改后的题干", question.getStem());
        assertEquals(ExamQuestionDifficultyEnum.HARD.getDifficulty(), question.getDifficulty());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testUpdateQuestion_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> questionService.updateQuestion(
                buildSingleReqVO(single.getBankId()).setId(-1L)), QUESTION_NOT_EXISTS);
    }

    @Test
    public void testUpdateQuestion_bankDisabledWithoutChange() {
        // mock 数据：试题所在的题库被停用
        Long bankId = createBank("原题库", false);
        Long questionId = questionService.createQuestion(buildSingleReqVO(bankId));
        bankMapper.updateById(new ExamBankDO().setId(bankId).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：题库没有变化，仍然拒绝
        assertServiceException(() -> questionService.updateQuestion(buildSingleReqVO(bankId).setId(questionId)),
                BANK_DISABLED, "原题库");
    }

    @Test
    public void testUpdateQuestion_knowledgeDisabledWithoutChange() {
        // mock 数据：试题关联的知识点被停用
        Long knowledgeId = createKnowledge("原知识点", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long questionId = questionService.createQuestion(buildSingleReqVO(single.getBankId()).setKnowledgeId(knowledgeId));
        categoryMapper.updateById(new ExamCategoryDO().setId(knowledgeId).setStatus(CommonStatusEnum.DISABLE.getStatus()));

        // 调用，并断言异常：知识点没有变化，仍然拒绝
        assertServiceException(() -> questionService.updateQuestion(buildSingleReqVO(single.getBankId())
                .setId(questionId).setKnowledgeId(knowledgeId)), CATEGORY_DISABLED, "原知识点");
    }

    @Test
    public void testUpdateQuestion_clearAnalysis() {
        // 准备参数
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setId(single.getId()).setAnalysis(null);

        // 调用
        questionService.updateQuestion(reqVO);
        // 断言
        assertEquals("", questionMapper.selectById(single.getId()).getAnalysis());
    }

    @Test
    public void testUpdateQuestion_lockType() {
        // 准备参数：传入其它题型
        ExamQuestionSaveReqVO reqVO = buildSingleReqVO(single.getBankId()).setId(single.getId())
                .setType(ExamQuestionTypeEnum.JUDGE.getType());

        // 调用
        questionService.updateQuestion(reqVO);
        // 断言：沿用原题型，选项、答案按单选题保存
        ExamQuestionDO question = questionMapper.selectById(single.getId());
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), question.getType());
        assertEquals(2, question.getOptions().size());
        assertEquals(Collections.singletonList("B"), question.getStandardAnswer().getValues());
    }

    @Test
    public void testUpdateQuestion_changeBank() {
        // mock 数据：用户刷过该题
        Long bankId = createBank("目标题库", false);
        ExamUserQuestionDO userQuestion = createUserQuestion(USER_ID_A, single, true);

        // 调用
        questionService.updateQuestion(buildSingleReqVO(bankId).setId(single.getId()));
        // 断言：试题与用户刷题记录的题库同步变更
        assertEquals(bankId, questionMapper.selectById(single.getId()).getBankId());
        ExamUserQuestionDO dbUserQuestion = userQuestionMapper.selectById(userQuestion.getId());
        assertEquals(bankId, dbUserQuestion.getBankId());
        assertEquals(ExamQuestionTypeEnum.SINGLE.getType(), dbUserQuestion.getQuestionType());
    }

    @Test
    public void testUpdateQuestionStatusList() {
        // 调用
        questionService.updateQuestionStatusList(Arrays.asList(single.getId(), multiple.getId()),
                CommonStatusEnum.DISABLE.getStatus());
        // 断言
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), questionMapper.selectById(single.getId()).getStatus());
        assertEquals(CommonStatusEnum.DISABLE.getStatus(), questionMapper.selectById(multiple.getId()).getStatus());
        assertEquals(CommonStatusEnum.ENABLE.getStatus(), questionMapper.selectById(blank.getId()).getStatus());
    }

    @Test
    public void testUpdateQuestionBankList_success() {
        // mock 数据
        Long bankId = createBank("移动目标题库", false);
        ExamUserQuestionDO userQuestion = createUserQuestion(USER_ID_A, single, true);
        // 准备参数
        ExamQuestionUpdateBankReqVO reqVO = new ExamQuestionUpdateBankReqVO();
        reqVO.setIds(Arrays.asList(single.getId(), multiple.getId()));
        reqVO.setBankId(bankId);

        // 调用
        questionService.updateQuestionBankList(reqVO);
        // 断言
        assertEquals(bankId, questionMapper.selectById(single.getId()).getBankId());
        assertEquals(bankId, questionMapper.selectById(multiple.getId()).getBankId());
        assertEquals(single.getBankId(), questionMapper.selectById(blank.getId()).getBankId());
        assertEquals(bankId, userQuestionMapper.selectById(userQuestion.getId()).getBankId());
    }

    @Test
    public void testUpdateQuestionBankList_bankDisabled() {
        // mock 数据
        Long bankId = createDisabledBank("停用目标题库");
        // 准备参数
        ExamQuestionUpdateBankReqVO reqVO = new ExamQuestionUpdateBankReqVO();
        reqVO.setIds(Collections.singletonList(single.getId()));
        reqVO.setBankId(bankId);

        // 调用，并断言异常
        assertServiceException(() -> questionService.updateQuestionBankList(reqVO), BANK_DISABLED, "停用目标题库");
        // 断言
        assertEquals(single.getBankId(), questionMapper.selectById(single.getId()).getBankId());
    }

    @Test
    public void testDeleteQuestion_success() {
        // 调用
        questionService.deleteQuestion(essay.getId());
        // 断言
        assertNull(questionMapper.selectById(essay.getId()));
    }

    @Test
    public void testDeleteQuestion_usedByPaper() {
        // mock 数据：试卷使用了单选题
        createPaper(false);

        // 调用，并断言异常
        assertServiceException(() -> questionService.deleteQuestion(single.getId()), QUESTION_USED_BY_PAPER, 1L);
        // 断言
        assertNotNull(questionMapper.selectById(single.getId()));
    }

    @Test
    public void testGetQuestionPage_knowledge() {
        // mock 数据：父知识点下有子知识点，另有一个无关的知识点
        Long bankId = createBank("分页题库", false);
        Long parentId = createKnowledge("父知识点", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long childId = createKnowledge("子知识点", parentId, CommonStatusEnum.ENABLE.getStatus());
        Long otherId = createKnowledge("其它知识点", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long parentQuestionId = questionService.createQuestion(buildSingleReqVO(bankId).setKnowledgeId(parentId));
        Long childQuestionId = questionService.createQuestion(buildSingleReqVO(bankId).setKnowledgeId(childId));
        Long otherQuestionId = questionService.createQuestion(buildSingleReqVO(bankId).setKnowledgeId(otherId));
        Long noneQuestionId = questionService.createQuestion(buildSingleReqVO(bankId));

        // 调用：按父知识点查询，包含它的下级
        ExamQuestionPageReqVO reqVO = new ExamQuestionPageReqVO();
        reqVO.setBankId(bankId);
        reqVO.setKnowledgeId(parentId);
        PageResult<ExamQuestionDO> pageResult = questionService.getQuestionPage(reqVO);
        // 断言
        assertEquals(2, pageResult.getTotal());
        assertEquals(new HashSet<>(Arrays.asList(parentQuestionId, childQuestionId)),
                convertSet(pageResult.getList(), ExamQuestionDO::getId));

        // 调用：知识点为 0，表示不限
        reqVO.setKnowledgeId(ExamQuestionDO.KNOWLEDGE_ID_NONE);
        pageResult = questionService.getQuestionPage(reqVO);
        // 断言
        assertEquals(4, pageResult.getTotal());
        assertEquals(new HashSet<>(Arrays.asList(parentQuestionId, childQuestionId, otherQuestionId, noneQuestionId)),
                convertSet(pageResult.getList(), ExamQuestionDO::getId));
    }

    @Test
    public void testGetQuestionStat() {
        // mock 数据：单选题被 1 份试卷使用，考生 A 作答正确；考生 B 的错题本中有该题
        Long examinationId = createExam(false, reqVO -> {
        });
        submitAnswer(examinationId, USER_ID_A, false);
        createUserQuestion(USER_ID_B, single, true);

        // 调用
        ExamQuestionStatRespVO stat = questionService.getQuestionStat(single.getId());
        // 断言
        assertEquals(1L, stat.getPaperCount());
        assertEquals(1L, stat.getAnswerCount());
        assertEquals(1L, stat.getRightCount());
        assertEquals(0L, stat.getPartialCount());
        assertEquals(1L, stat.getWrongUserCount());
    }

    @Test
    public void testParseQuestionText_invalidRowDoesNotPolluteDuplicateCount() {
        // 准备参数：第 1 题缺答案（有错），第 2 题同题干但合法
        Long bankId = createBank("导入题库", false);
        String text = "1. [单选] 同题干测试\nA. 甲\nB. 乙\n\n2. [单选] 同题干测试\nA. 甲\nB. 乙\n答案：A";

        // 调用
        ExamQuestionImportRespVO respVO = questionService.parseQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(text).setSkipDuplicate(true));
        // 断言
        assertEquals(2, respVO.getItems().size());
        assertEquals(1, respVO.getErrorCount());
        assertEquals(1, respVO.getValidCount());
        assertEquals(0, respVO.getDuplicateCount());
        assertFalse(respVO.getItems().get(1).getDuplicate());
    }

    @Test
    public void testParseQuestionText_duplicateKnowledgeName() {
        // mock 数据：两个大类下各有一个同名知识点
        Long bankId = createBank("重名知识点题库", false);
        Long parentId1 = createKnowledge("大类一", 0L, CommonStatusEnum.ENABLE.getStatus());
        Long parentId2 = createKnowledge("大类二", 0L, CommonStatusEnum.ENABLE.getStatus());
        createKnowledge("安全", parentId1, CommonStatusEnum.ENABLE.getStatus());
        createKnowledge("安全", parentId2, CommonStatusEnum.ENABLE.getStatus());
        // 准备参数
        String text = "1. [判断] 必须戴安全帽\n答案：正确\n知识点：安全";

        // 调用
        ExamQuestionImportRespVO respVO = questionService.parseQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(text));
        // 断言
        assertEquals(1, respVO.getErrorCount());
        assertTrue(respVO.getItems().get(0).getErrors().stream().anyMatch(msg -> msg.contains("重名")));
    }

    @Test
    public void testParseQuestionText_bankDisabled() {
        // mock 数据
        Long bankId = createDisabledBank("停用导入题库");

        // 调用，并断言异常
        assertServiceException(() -> questionService.parseQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT)), BANK_DISABLED, "停用导入题库");
    }

    @Test
    public void testImportQuestionText_success() {
        // 准备参数
        Long bankId = createBank("文本落库题库", false);

        // 调用
        ExamQuestionImportRespVO respVO = questionService.importQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT));
        // 断言：预检通过的试题真正落库，选项保留纯文本
        assertEquals(2, respVO.getImportCount());
        List<ExamQuestionDO> questions = questionMapper.selectList(ExamQuestionDO::getBankId, bankId);
        assertEquals(2, questions.size());
        ExamQuestionDO question = findByType(questions, ExamQuestionTypeEnum.SINGLE);
        assertEquals("List<String>", question.getOptions().get(0).getContent());
        assertEquals(Collections.singletonList("A"), question.getStandardAnswer().getValues());
        assertEquals(ExamQuestionTypeEnum.JUDGE.getType(), findByType(questions, ExamQuestionTypeEnum.JUDGE).getType());
    }

    @Test
    public void testImportQuestionText_skipDuplicate() {
        // mock 数据：题库中已有相同的试题
        Long bankId = createBank("查重题库", false);
        questionService.importQuestionText(new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT));

        // 调用：跳过疑似重复
        ExamQuestionImportRespVO skipRespVO = questionService.importQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT).setSkipDuplicate(true));
        // 断言
        assertEquals(2, skipRespVO.getDuplicateCount());
        assertEquals(0, skipRespVO.getImportCount());
        assertEquals(2L, questionMapper.selectCountByBankId(bankId));

        // 调用：不跳过疑似重复
        ExamQuestionImportRespVO importRespVO = questionService.importQuestionText(
                new ExamQuestionTextImportReqVO().setBankId(bankId).setText(TEXT).setSkipDuplicate(false));
        // 断言
        assertEquals(2, importRespVO.getImportCount());
        assertEquals(4L, questionMapper.selectCountByBankId(bankId));
    }

    @Test
    public void testParseExcelRow_allowAttachment() {
        // 准备参数
        ExamQuestionImportExcelVO yesRow = new ExamQuestionImportExcelVO().setType("简答题")
                .setStem("简述要求").setAnswer("按规范执行").setAllowAttachment("是");
        ExamQuestionImportExcelVO noRow = new ExamQuestionImportExcelVO().setType("简答题")
                .setStem("简述要求").setAnswer("按规范执行").setAllowAttachment("否");
        ExamQuestionImportExcelVO badRow = new ExamQuestionImportExcelVO().setType("简答题")
                .setStem("简述要求").setAnswer("按规范执行").setAllowAttachment("随便");

        // 调用
        ExamQuestionImportItemRespVO yesItem = questionService.parseExcelRow(yesRow);
        ExamQuestionImportItemRespVO noItem = questionService.parseExcelRow(noRow);
        ExamQuestionImportItemRespVO badItem = questionService.parseExcelRow(badRow);
        // 断言
        assertTrue(yesItem.getErrors().isEmpty());
        assertTrue(Boolean.TRUE.equals(yesItem.getQuestion().getAllowAttachment()));
        assertTrue(noItem.getErrors().isEmpty());
        assertFalse(Boolean.TRUE.equals(noItem.getQuestion().getAllowAttachment()));
        assertFalse(badItem.getErrors().isEmpty());
    }

    @Test
    public void testParseQuestionExcel() throws IOException {
        // 准备参数：第 1 行合法，第 2 行缺少答案
        Long bankId = createBank("Excel 预检题库", false);
        MockMultipartFile file = buildExcelFile(
                buildExcelRow("单选题", "a < 10 成立的是", "a < 10", "a > 10", "A"),
                buildExcelRow("单选题", "缺少答案的试题", "甲", "乙", null));

        // 调用
        ExamQuestionImportRespVO respVO = questionService.parseQuestionExcel(bankId, file);
        // 断言：只预检，不落库
        assertEquals(2, respVO.getItems().size());
        assertEquals(1, respVO.getValidCount());
        assertEquals(1, respVO.getErrorCount());
        assertEquals(3, respVO.getItems().get(1).getStartLine());
        assertEquals("a < 10", respVO.getItems().get(0).getQuestion().getOptions().get(0).getContent());
        assertEquals(0L, questionMapper.selectCountByBankId(bankId));
    }

    @Test
    public void testParseQuestionExcel_bankDisabled() throws IOException {
        // mock 数据
        Long bankId = createDisabledBank("停用 Excel 题库");
        // 准备参数
        MockMultipartFile file = buildExcelFile(buildExcelRow("单选题", "题干", "甲", "乙", "A"));

        // 调用，并断言异常
        assertServiceException(() -> questionService.parseQuestionExcel(bankId, file),
                BANK_DISABLED, "停用 Excel 题库");
    }

    @Test
    public void testImportQuestionExcel() throws IOException {
        // 准备参数：第 1 行合法，第 2 行缺少答案
        Long bankId = createBank("Excel 导入题库", false);
        MockMultipartFile file = buildExcelFile(
                buildExcelRow("单选题", "泛型列表是", "List<String>", "Map<K, V>", "A"),
                buildExcelRow("单选题", "缺少答案的试题", "甲", "乙", null));

        // 调用
        ExamQuestionImportRespVO respVO = questionService.importQuestionExcel(bankId, file, true);
        // 断言：只导入预检通过的行，选项保留纯文本
        assertEquals(1, respVO.getImportCount());
        assertEquals(1, respVO.getErrorCount());
        List<ExamQuestionDO> questions = questionMapper.selectList(ExamQuestionDO::getBankId, bankId);
        assertEquals(1, questions.size());
        assertEquals("List<String>", questions.get(0).getOptions().get(0).getContent());
        assertEquals("Map<K, V>", questions.get(0).getOptions().get(1).getContent());
    }

    private ExamQuestionSaveReqVO buildSingleReqVO(Long bankId) {
        return new ExamQuestionSaveReqVO().setBankId(bankId).setKnowledgeId(ExamQuestionDO.KNOWLEDGE_ID_NONE)
                .setType(ExamQuestionTypeEnum.SINGLE.getType())
                .setDifficulty(ExamQuestionDifficultyEnum.MEDIUM.getDifficulty()).setStem("火警电话是？")
                .setOptions(Arrays.asList(new ExamQuestionDO.Option("A", "110"), new ExamQuestionDO.Option("B", "119")))
                .setStandardAnswer(new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("B")))
                .setAnalysis("火警电话为 119").setDefaultScore(new BigDecimal("2"))
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
    }

    private Long createDisabledBank(String name) {
        Long bankId = createBank(name, false);
        bankMapper.updateById(new ExamBankDO().setId(bankId).setStatus(CommonStatusEnum.DISABLE.getStatus()));
        return bankId;
    }

    private Long createKnowledge(String name, Long parentId, Integer status) {
        ExamCategoryDO category = new ExamCategoryDO().setType(ExamCategoryTypeEnum.KNOWLEDGE.getType())
                .setParentId(parentId).setName(name).setSort(1).setStatus(status);
        categoryMapper.insert(category);
        return category.getId();
    }

    private ExamUserQuestionDO createUserQuestion(Long userId, ExamQuestionDO question, boolean wrong) {
        ExamUserQuestionDO userQuestion = new ExamUserQuestionDO().setUserId(userId).setQuestionId(question.getId())
                .setBankId(question.getBankId()).setQuestionType(question.getType()).setWrong(wrong)
                .setWrongCount(wrong ? 1 : 0).setRightStreak(0).setFavorite(false);
        userQuestionMapper.insert(userQuestion);
        return userQuestion;
    }

    private ExamQuestionDO findByType(List<ExamQuestionDO> questions, ExamQuestionTypeEnum type) {
        return questions.stream().filter(question -> type.getType().equals(question.getType())).findFirst()
                .orElseThrow(() -> new AssertionError("缺少题型 " + type.getName()));
    }

    private ExamQuestionImportExcelVO buildExcelRow(String type, String stem, String optionA, String optionB,
                                                    String answer) {
        return new ExamQuestionImportExcelVO().setType(type).setStem(stem).setOptionA(optionA).setOptionB(optionB)
                .setAnswer(answer).setDefaultScore("2");
    }

    private MockMultipartFile buildExcelFile(ExamQuestionImportExcelVO... rows) throws IOException {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            FesodSheet.write(output, ExamQuestionImportExcelVO.class).sheet("试题列表").doWrite(Arrays.asList(rows));
            return new MockMultipartFile("file", "试题.xlsx", null, output.toByteArray());
        }
    }

}
