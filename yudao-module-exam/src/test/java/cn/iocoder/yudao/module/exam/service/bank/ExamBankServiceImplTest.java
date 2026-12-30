package cn.iocoder.yudao.module.exam.service.bank;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.bank.vo.ExamBankSaveReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDocumentDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.category.ExamCategoryDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankDocumentMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.category.ExamCategoryMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.enums.category.ExamCategoryTypeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionService;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dept.dto.DeptRespDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.BANK_HAS_DOCUMENT;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.BANK_HAS_QUESTION;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.BANK_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CATEGORY_DISABLED;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.PRACTICE_BANK_NOT_OPEN;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ExamBankServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import({ExamBankServiceImpl.class, ExamBankDocumentServiceImpl.class, ExamCategoryServiceImpl.class,
        ExamQuestionServiceImpl.class})
public class ExamBankServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;

    @Resource
    private ExamBankServiceImpl bankService;

    @Resource
    private ExamBankMapper bankMapper;
    @Resource
    private ExamBankDocumentMapper bankDocumentMapper;
    @Resource
    private ExamCategoryMapper categoryMapper;
    @Resource
    private ExamQuestionMapper questionMapper;

    @MockitoBean
    private ExamPaperService paperService;
    @MockitoBean
    private ExamExaminationService examService;
    @MockitoBean
    private ExamAnswerService answerService;
    @MockitoBean
    private ExamUserQuestionService userQuestionService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;

    /**
     * 对全员开放刷题的「题库」，包含单选、多选、填空、简答各 1 题
     */
    private Long defaultBankId;

    @BeforeEach
    public void setUp() {
        // mock 方法：用户 A 在部门 10
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(USER_ID_A);
        user.setDeptId(10L);
        user.setStatus(CommonStatusEnum.ENABLE.getStatus());
        when(adminUserApi.getUser(USER_ID_A)).thenReturn(user);

        // mock 数据：题库与试题
        defaultBankId = createBank("题库", true);
        for (ExamQuestionTypeEnum type : Arrays.asList(ExamQuestionTypeEnum.SINGLE, ExamQuestionTypeEnum.MULTIPLE,
                ExamQuestionTypeEnum.BLANK, ExamQuestionTypeEnum.ESSAY)) {
            questionMapper.insert(new ExamQuestionDO().setBankId(defaultBankId).setKnowledgeId(0L)
                    .setType(type.getType()).setDifficulty(2).setStem(type.getName())
                    .setStandardAnswer(new ExamQuestionDO.StandardAnswer()).setScoreRule(new ExamQuestionDO.ScoreRule())
                    .setAnalysis("").setAllowAttachment(false).setDefaultScore(new BigDecimal("2"))
                    .setStatus(CommonStatusEnum.ENABLE.getStatus()));
        }
    }

    @Test
    public void testCreateBank_nameDuplicate() {
        // 准备参数：与 setUp 已创建的「题库」重名
        ExamBankSaveReqVO createReqVO = new ExamBankSaveReqVO().setName("题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(false);

        // 调用，并断言异常
        assertServiceException(() -> bankService.createBank(createReqVO), BANK_NAME_DUPLICATE, "题库");
    }

    @Test
    public void testUpdateBank_nameDuplicate() {
        // mock 数据
        Long bankId = createBank("另一个题库", false);
        // 准备参数：改成 setUp 已创建的「题库」
        ExamBankSaveReqVO updateReqVO = new ExamBankSaveReqVO().setId(bankId).setName("题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(false);

        // 调用，并断言异常
        assertServiceException(() -> bankService.updateBank(updateReqVO), BANK_NAME_DUPLICATE, "题库");
    }

    @Test
    public void testUpdateBank_categoryDisabled() {
        // mock 数据：在启用的分类下新增题库
        ExamCategoryDO category = new ExamCategoryDO().setType(ExamCategoryTypeEnum.BANK.getType())
                .setParentId(ExamCategoryDO.PARENT_ID_ROOT).setName("安全类").setSort(1)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        categoryMapper.insert(category);
        Long bankId = bankService.createBank(new ExamBankSaveReqVO().setName("安全题库")
                .setCategoryId(category.getId()).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setPracticeEnabled(false));
        // mock 数据：停用分类
        ExamCategoryDO updateObj = new ExamCategoryDO().setId(category.getId())
                .setStatus(CommonStatusEnum.DISABLE.getStatus());
        categoryMapper.updateById(updateObj);
        // 准备参数：分类没有变化
        ExamBankSaveReqVO updateReqVO = new ExamBankSaveReqVO().setId(bankId).setName("安全题库")
                .setCategoryId(category.getId()).setStatus(CommonStatusEnum.ENABLE.getStatus())
                .setPracticeEnabled(false);

        // 调用，并断言异常
        assertServiceException(() -> bankService.updateBank(updateReqVO), CATEGORY_DISABLED, "安全类");
    }

    @Test
    public void testUpdateBank_clearDeptId() {
        // 准备参数
        ExamBankSaveReqVO createReqVO = new ExamBankSaveReqVO().setName("部门题库").setCategoryId(0L)
                .setDeptId(10L).setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(false);
        Long bankId = bankService.createBank(createReqVO);
        assertEquals(10L, bankMapper.selectById(bankId).getDeptId());

        // 调用：先改非空部门，再清空归属部门
        bankService.updateBank(new ExamBankSaveReqVO().setId(bankId).setName("部门题库").setCategoryId(0L)
                .setDeptId(20L).setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(false));
        // 断言
        assertEquals(20L, bankMapper.selectById(bankId).getDeptId());

        // 调用
        bankService.updateBank(new ExamBankSaveReqVO().setId(bankId).setName("部门题库").setCategoryId(0L)
                .setDeptId(null).setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(false));
        // 断言
        ExamBankDO updated = bankMapper.selectById(bankId);
        assertNull(updated.getDeptId());
    }

    @Test
    public void testCreateBank_practiceAllDept() {
        // 准备参数：开放刷题，不传部门表示全员
        ExamBankSaveReqVO createReqVO = new ExamBankSaveReqVO().setName("全员刷题题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(true).setPracticeDeptIds(null);

        // 调用
        Long bankId = bankService.createBank(createReqVO);
        // 断言
        ExamBankDO bank = bankMapper.selectById(bankId);
        assertTrue(bank.getPracticeEnabled());
        assertEquals(Collections.emptyList(), bank.getPracticeDeptIds());
        assertTrue(convertSet(bankService.getPracticeBankList(USER_ID_A), ExamBankDO::getId).contains(bankId));
    }

    @Test
    public void testUpdateBank_practiceConfig() {
        // mock 数据：开放全员刷题的题库
        Long bankId = bankService.createBank(new ExamBankSaveReqVO().setName("刷题题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(true));

        // 调用：改为对指定部门开放
        bankService.updateBank(new ExamBankSaveReqVO().setId(bankId).setName("刷题题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(true)
                .setPracticeDeptIds(Arrays.asList(20L, 30L)));
        // 断言
        ExamBankDO deptBank = bankMapper.selectById(bankId);
        assertTrue(deptBank.getPracticeEnabled());
        assertEquals(Arrays.asList(20L, 30L), deptBank.getPracticeDeptIds());

        // 调用：关闭刷题，传入的部门不保存
        bankService.updateBank(new ExamBankSaveReqVO().setId(bankId).setName("刷题题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(false)
                .setPracticeDeptIds(Collections.singletonList(20L)));
        // 断言
        ExamBankDO closedBank = bankMapper.selectById(bankId);
        assertFalse(closedBank.getPracticeEnabled());
        assertEquals(Collections.emptyList(), closedBank.getPracticeDeptIds());
        assertServiceException(() -> bankService.validateBankPractice(bankId, USER_ID_A), PRACTICE_BANK_NOT_OPEN);
    }

    @Test
    public void testUpdateBank_practiceUserIds() {
        // mock 数据：开放全员刷题的题库
        Long bankId = bankService.createBank(new ExamBankSaveReqVO().setName("刷题题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(true));
        assertEquals(Collections.emptyList(), bankMapper.selectById(bankId).getPracticeUserIds());

        // 调用：改为对指定人员开放，包含重复的用户
        bankService.updateBank(new ExamBankSaveReqVO().setId(bankId).setName("刷题题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(true)
                .setPracticeUserIds(Arrays.asList(USER_ID_A, USER_ID_B, USER_ID_A)));
        // 断言：去重后保存，并校验用户
        assertEquals(Arrays.asList(USER_ID_A, USER_ID_B), bankMapper.selectById(bankId).getPracticeUserIds());
        verify(adminUserApi).validateUserList(new HashSet<>(Arrays.asList(USER_ID_A, USER_ID_B)));

        // 调用：关闭刷题，传入的部门、用户都不保存
        bankService.updateBank(new ExamBankSaveReqVO().setId(bankId).setName("刷题题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(false)
                .setPracticeDeptIds(Collections.singletonList(20L))
                .setPracticeUserIds(Collections.singletonList(USER_ID_A)));
        // 断言
        ExamBankDO closedBank = bankMapper.selectById(bankId);
        assertEquals(Collections.emptyList(), closedBank.getPracticeDeptIds());
        assertEquals(Collections.emptyList(), closedBank.getPracticeUserIds());
    }

    @Test
    public void testCreateBank_practiceUserInvalid() {
        // mock 方法：用户不存在
        doThrow(exception(USER_NOT_EXISTS)).when(adminUserApi).validateUserList(anyCollection());
        // 准备参数
        ExamBankSaveReqVO createReqVO = new ExamBankSaveReqVO().setName("指定人员题库").setCategoryId(0L)
                .setStatus(CommonStatusEnum.ENABLE.getStatus()).setPracticeEnabled(true)
                .setPracticeUserIds(Collections.singletonList(USER_ID_B));

        // 调用，并断言异常
        assertServiceException(() -> bankService.createBank(createReqVO), USER_NOT_EXISTS);
        // 断言：未插入题库
        assertNull(bankMapper.selectByName("指定人员题库"));
    }

    @Test
    public void testDeleteBank_hasQuestion() {
        // 调用，并断言异常
        assertServiceException(() -> bankService.deleteBank(defaultBankId), BANK_HAS_QUESTION, 4L);
    }

    @Test
    public void testDeleteBank_hasDocument() {
        // mock 数据：题库没有试题，只有 1 份停用的参考资料
        Long bankId = createBank("资料题库", true);
        ExamBankDocumentDO document = new ExamBankDocumentDO().setBankId(bankId).setTitle("消防手册")
                .setSort(0).setStatus(CommonStatusEnum.DISABLE.getStatus());
        bankDocumentMapper.insert(document);

        // 调用，并断言异常
        assertServiceException(() -> bankService.deleteBank(bankId), BANK_HAS_DOCUMENT, 1L);

        // 调用：删除参考资料后，可以删除题库
        bankDocumentMapper.deleteById(document.getId());
        bankService.deleteBank(bankId);
        // 断言
        assertNull(bankMapper.selectById(bankId));
    }

    @Test
    public void testGetPracticeBankList_allDept() {
        // mock 数据：setUp 中的「题库」已对全员开放，再准备一个未开放的题库
        Long closedBankId = createBank("未开放题库", false);

        // 调用
        List<ExamBankDO> list = bankService.getPracticeBankList(USER_ID_A);
        // 断言
        Set<Long> bankIds = convertSet(list, ExamBankDO::getId);
        assertTrue(bankIds.contains(defaultBankId));
        assertFalse(bankIds.contains(closedBankId));
    }

    @Test
    public void testValidateBankPractice_childDept() {
        // mock 数据：只对部门 5 开放，用户所在的部门 10 是它的下级
        Long bankId = createPracticeBank("下级部门题库", true, Collections.singletonList(5L));
        // mock 方法
        DeptRespDTO child = new DeptRespDTO();
        child.setId(10L);
        child.setParentId(5L);
        when(deptApi.getChildDeptList(anyCollection())).thenReturn(Collections.singletonList(child));

        // 调用
        ExamBankDO bank = bankService.validateBankPractice(bankId, USER_ID_A);
        // 断言
        assertEquals(bankId, bank.getId());
        assertTrue(convertSet(bankService.getPracticeBankList(USER_ID_A), ExamBankDO::getId).contains(bankId));
    }

    @Test
    public void testGetPracticeBankList_multipleDept() {
        // mock 数据：两个题库分别对部门 5、部门 20 开放；用户所在的部门 10，只是部门 5 的下级
        Long openBankId = createPracticeBank("上级部门题库", true, Collections.singletonList(5L));
        Long otherBankId = createPracticeBank("其他部门题库", true, Collections.singletonList(20L));
        // mock 方法
        DeptRespDTO child = new DeptRespDTO();
        child.setId(10L);
        child.setParentId(5L);
        when(deptApi.getChildDeptList(anyCollection())).thenReturn(Collections.singletonList(child));

        // 调用
        List<ExamBankDO> list = bankService.getPracticeBankList(USER_ID_A);
        // 断言：部门只查询 1 次，且不会串到其他部门的题库
        Set<Long> bankIds = convertSet(list, ExamBankDO::getId);
        assertTrue(bankIds.contains(openBankId));
        assertFalse(bankIds.contains(otherBankId));
        verify(deptApi, times(1)).getChildDeptList(anyCollection());
    }

    @Test
    public void testValidateBankPractice_deptNotMatch() {
        // mock 数据：只对部门 20 开放，且没有下级部门；用户在部门 10
        Long bankId = createPracticeBank("其他部门题库", true, Collections.singletonList(20L));

        // 调用，并断言异常
        assertServiceException(() -> bankService.validateBankPractice(bankId, USER_ID_A), PRACTICE_BANK_NOT_OPEN);
        // 断言
        assertFalse(convertSet(bankService.getPracticeBankList(USER_ID_A), ExamBankDO::getId).contains(bankId));
    }

    @Test
    public void testValidateBankPractice_user() {
        // mock 数据：只对用户 A 开放
        Long bankId = createPracticeBank("指定人员题库", true, Collections.emptyList(),
                Collections.singletonList(USER_ID_A));

        // 调用，并断言：命中个人授权，不需要查询部门
        assertEquals(bankId, bankService.validateBankPractice(bankId, USER_ID_A).getId());
        assertTrue(convertSet(bankService.getPracticeBankList(USER_ID_A), ExamBankDO::getId).contains(bankId));
        verify(deptApi, never()).getChildDeptList(anyCollection());

        // 调用，并断言异常：未授权的用户、空用户不能刷题，不会当成全员开放
        assertServiceException(() -> bankService.validateBankPractice(bankId, USER_ID_B), PRACTICE_BANK_NOT_OPEN);
        assertServiceException(() -> bankService.validateBankPractice(bankId, null), PRACTICE_BANK_NOT_OPEN);
        // 断言
        assertFalse(convertSet(bankService.getPracticeBankList(USER_ID_B), ExamBankDO::getId).contains(bankId));
    }

    @Test
    public void testValidateBankPractice_deptOrUser() {
        // mock 数据：同时对部门 10、用户 B 开放；用户 A 在部门 10，用户 B 在部门 20，用户 103 都不命中
        Long bankId = createPracticeBank("部门和人员题库", true, Collections.singletonList(10L),
                Collections.singletonList(USER_ID_B));
        // mock 方法
        AdminUserRespDTO userB = new AdminUserRespDTO();
        userB.setId(USER_ID_B);
        userB.setDeptId(20L);
        when(adminUserApi.getUser(USER_ID_B)).thenReturn(userB);
        AdminUserRespDTO otherUser = new AdminUserRespDTO();
        otherUser.setId(103L);
        otherUser.setDeptId(20L);
        when(adminUserApi.getUser(103L)).thenReturn(otherUser);

        // 调用，并断言：命中部门或个人授权的任意一项即可
        assertEquals(bankId, bankService.validateBankPractice(bankId, USER_ID_A).getId());
        assertEquals(bankId, bankService.validateBankPractice(bankId, USER_ID_B).getId());

        // 调用，并断言异常：部门、个人授权都没有命中
        assertServiceException(() -> bankService.validateBankPractice(bankId, 103L), PRACTICE_BANK_NOT_OPEN);
    }

    @Test
    public void testValidateBankPractice_notOpen() {
        // mock 数据
        Long bankId = createBank("未开放题库", false);

        // 调用，并断言异常
        assertServiceException(() -> bankService.validateBankPractice(bankId, USER_ID_A), PRACTICE_BANK_NOT_OPEN);
    }

    @Test
    public void testGetSimpleBankList() {
        // mock 数据：setUp 中的「题库」为启用，再准备一个停用的题库
        ExamBankDO disabledBank = new ExamBankDO().setCategoryId(0L).setName("停用题库")
                .setPracticeEnabled(false).setPracticeDeptIds(new ArrayList<>())
                .setStatus(CommonStatusEnum.DISABLE.getStatus());
        bankMapper.insert(disabledBank);

        // 调用：不传状态
        List<ExamBankDO> allList = bankService.getSimpleBankList(null);
        // 断言
        Set<Long> allIds = convertSet(allList, ExamBankDO::getId);
        assertEquals(2, allList.size());
        assertTrue(allIds.contains(defaultBankId));
        assertTrue(allIds.contains(disabledBank.getId()));

        // 调用：只查启用
        List<ExamBankDO> enableList = bankService.getSimpleBankList(CommonStatusEnum.ENABLE.getStatus());
        // 断言
        assertEquals(1, enableList.size());
        assertEquals(defaultBankId, enableList.get(0).getId());
    }

    private Long createBank(String name, boolean practiceEnabled) {
        return createPracticeBank(name, practiceEnabled, Collections.emptyList());
    }

    /**
     * 新增指定开放范围的题库
     *
     * @param name 题库名称
     * @param practiceEnabled 是否开放刷题
     * @param practiceDeptIds 开放刷题的部门编号列表
     * @return 题库编号
     */
    private Long createPracticeBank(String name, boolean practiceEnabled, List<Long> practiceDeptIds) {
        return createPracticeBank(name, practiceEnabled, practiceDeptIds, Collections.emptyList());
    }

    private Long createPracticeBank(String name, boolean practiceEnabled, List<Long> practiceDeptIds,
                                    List<Long> practiceUserIds) {
        ExamBankDO bank = new ExamBankDO().setCategoryId(0L).setName(name)
                .setPracticeEnabled(practiceEnabled).setPracticeDeptIds(new ArrayList<>(practiceDeptIds))
                .setPracticeUserIds(new ArrayList<>(practiceUserIds))
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMapper.insert(bank);
        return bank.getId();
    }

}
