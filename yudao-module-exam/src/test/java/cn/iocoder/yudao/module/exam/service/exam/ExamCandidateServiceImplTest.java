package cn.iocoder.yudao.module.exam.service.exam;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateAddReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateImportExcelVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidateImportRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.candidate.ExamCandidatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.CANDIDATE_IMPORT_LIST_IS_EMPTY;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link ExamCandidateServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration({TransactionAutoConfiguration.class, // 开启事务，使 @Transactional 与 TransactionTemplate 生效
        MybatisPlusJoinAutoConfiguration.class}) // 支持联表查询；需要在 MyBatis Plus 之后加载，所以不放在 @Import 中
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamCandidateServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;
    private static final Long MARKER_USER_ID = 201L;
    private static final Long ADMIN_USER_ID = 1L;
    private static final String USER_IP = "127.0.0.1";

    @Resource
    private ExamPaperService paperService;
    @Resource
    private ExamExaminationService examService;
    @Resource
    private ExamAnswerService answerService;

    @Resource
    private ExamBankMapper bankMapper;
    @Resource
    private ExamQuestionMapper questionMapper;
    @Resource
    private ExamAnswerQuestionMapper answerQuestionMapper;

    @MockitoBean
    private ExamBankDocumentService bankDocumentService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private DeptApi deptApi;
    @MockitoBean
    private ConfigApi configApi;
    @MockitoBean
    private PasswordEncoder passwordEncoder;
    @MockitoBean
    private ExamCertificateService certificateService;
    @MockitoBean
    private ExamCertificateTemplateService certificateTemplateService;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO blank;
    private ExamQuestionDO essay;

    @Resource
    private ExamCandidateServiceImpl candidateService;

    @BeforeEach
    public void setUp() {
        // mock 方法：部门；default 方法调用真实实现，基于 getChildDeptList 计算
        lenient().when(deptApi.getSelfAndChildDeptIdList(anyCollection())).thenCallRealMethod();

        // mock 方法：用户
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        for (Long userId : Arrays.asList(ADMIN_USER_ID, USER_ID_A, USER_ID_B, MARKER_USER_ID)) {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(userId);
            user.setUsername("user" + userId);
            user.setMobile(String.valueOf(15600000000L + userId));
            user.setNickname("用户" + userId);
            user.setDeptId(10L);
            user.setStatus(CommonStatusEnum.ENABLE.getStatus());
            userMap.put(userId, user);
        }
        lenient().when(adminUserApi.getUserList(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> userIds = invocation.getArgument(0);
            return filterList(userMap.values(), user -> userIds.contains(user.getId()));
        });
        lenient().when(adminUserApi.getUser(anyLong())).thenAnswer(
                invocation -> userMap.get(invocation.<Long>getArgument(0)));
        lenient().when(adminUserApi.getUserMap(anyCollection())).thenReturn(userMap);
        lenient().when(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()))
                .thenReturn(new ArrayList<>(userMap.values()));
        lenient().when(adminUserApi.getUserListByDeptIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> deptIds = invocation.getArgument(0);
            return filterList(userMap.values(), user -> deptIds.contains(user.getDeptId()));
        });
        lenient().when(adminUserApi.getUserListByNickname(anyString())).thenAnswer(invocation -> {
            String nickname = invocation.getArgument(0);
            return filterList(userMap.values(), user -> user.getNickname().contains(nickname));
        });

        // mock 数据：试题
        Long bankId = createBank("题库", true);
        single = createQuestion(bankId, ExamQuestionTypeEnum.SINGLE,
                new ExamQuestionDO.StandardAnswer().setValues(Collections.singletonList("A")), new ExamQuestionDO.ScoreRule());
        multiple = createQuestion(bankId, ExamQuestionTypeEnum.MULTIPLE,
                new ExamQuestionDO.StandardAnswer().setValues(Arrays.asList("A", "B")),
                new ExamQuestionDO.ScoreRule().setPartialScoreMode(ExamPartialScoreModeEnum.HALF.getMode()));
        blank = createQuestion(bankId, ExamQuestionTypeEnum.BLANK, new ExamQuestionDO.StandardAnswer().setBlanks(
                Arrays.asList(Collections.singletonList("甲"), Collections.singletonList("乙"))), new ExamQuestionDO.ScoreRule());
        essay = createQuestion(bankId, ExamQuestionTypeEnum.ESSAY,
                new ExamQuestionDO.StandardAnswer().setText("参考答案"), new ExamQuestionDO.ScoreRule());
    }

    @Test
    public void testCreateCandidateListByScope_dept() {
        // 准备参数：指定部门；默认参数中的用户编号，不会保留
        Long examinationId = createExam(false, exam -> exam.setScopeType(ExamScopeTypeEnum.DEPT.getType())
                .setScopeDeptIds(Collections.singletonList(10L)));

        // 调用
        ExamExaminationDO exam = examService.getExam(examinationId);
        // 断言
        assertEquals(Collections.singletonList(10L), exam.getScopeDeptIds());
        assertEquals(Collections.emptyList(), exam.getScopeUserIds());
        assertEquals(4, candidateService.getCandidateListByExaminationId(examinationId).size());
    }

    @Test
    public void testGetCandidatePage_nicknameAndDept() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 方法：B 调到部门 20
        AdminUserRespDTO user = new AdminUserRespDTO();
        user.setId(USER_ID_B);
        when(adminUserApi.getUserListByDeptIds(Collections.singleton(20L))).thenReturn(Collections.singletonList(user));

        // 调用，并断言：没有筛选条件；空白昵称等同于没有筛选条件
        assertEquals(2L, candidateService.getCandidatePage(buildPageReqVO(examinationId, null, null)).getTotal());
        assertEquals(2L, candidateService.getCandidatePage(buildPageReqVO(examinationId, " ", null)).getTotal());

        // 调用，并断言：按昵称
        PageResult<ExamCandidateDO> pageResult = candidateService.getCandidatePage(
                buildPageReqVO(examinationId, "用户101", null));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(USER_ID_A, pageResult.getList().get(0).getUserId());

        // 调用，并断言：按部门，以用户当前的部门为准
        pageResult = candidateService.getCandidatePage(buildPageReqVO(examinationId, null, 20L));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(USER_ID_B, pageResult.getList().get(0).getUserId());

        // 调用，并断言：昵称、部门同时满足
        assertEquals(1L, candidateService.getCandidatePage(buildPageReqVO(examinationId, "用户102", 20L)).getTotal());
        assertEquals(0L, candidateService.getCandidatePage(buildPageReqVO(examinationId, "用户101", 20L)).getTotal());
    }

    @Test
    public void testGetCandidatePage_noUser() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 方法：部门下没有用户
        when(adminUserApi.getUserListByDeptIds(anyCollection())).thenReturn(Collections.emptyList());

        // 调用，并断言：没有匹配的用户时返回空，不会忽略筛选条件
        assertEquals(0L, candidateService.getCandidatePage(buildPageReqVO(examinationId, "不存在", null)).getTotal());
        assertEquals(0L, candidateService.getCandidatePage(buildPageReqVO(examinationId, null, 30L)).getTotal());
    }

    private static ExamCandidatePageReqVO buildPageReqVO(Long examinationId, String nickname, Long deptId) {
        return new ExamCandidatePageReqVO().setExaminationId(examinationId).setNickname(nickname).setDeptId(deptId);
    }

    @Test
    public void testGetCandidatePageByNoCertificate_nickname() {
        // 准备参数：A、B 都及格，且没有证书
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        submitAnswer(examinationId, USER_ID_B, false);
        ExamCertificatePendingUserPageReqVO reqVO = new ExamCertificatePendingUserPageReqVO()
                .setExaminationId(examinationId);

        // 调用，并断言
        assertEquals(2L, candidateService.getCandidatePageByNoCertificate(reqVO).getTotal());
        PageResult<ExamCandidateDO> pageResult = candidateService.getCandidatePageByNoCertificate(
                reqVO.setNickname("用户102"));
        assertEquals(1L, pageResult.getTotal());
        assertEquals(USER_ID_B, pageResult.getList().get(0).getUserId());
        assertEquals(0L, candidateService.getCandidatePageByNoCertificate(reqVO.setNickname("不存在")).getTotal());
    }

    @Test
    public void testAddCandidateList_restore() {
        // 准备参数：A 已移出，MARKER 不在名单中
        Long examinationId = createExam(false, exam -> {});
        ExamCandidateDO candidateA = candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A);
        candidateService.removeCandidate(candidateA.getId(), "移出");
        List<Long> userIds = Arrays.asList(USER_ID_A, USER_ID_B, MARKER_USER_ID);

        // 调用：追加 A、B、MARKER
        Integer count = candidateService.addCandidateList(new ExamCandidateAddReqVO().setExaminationId(examinationId)
                .setUserIds(userIds));
        // 断言：A 原地恢复，MARKER 新增，B 状态正常不处理
        assertEquals(2, count);
        verify(adminUserApi).validateUserList(new HashSet<>(userIds));
        ExamCandidateDO newCandidateA = candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(candidateA.getId(), newCandidateA.getId());
        assertEquals(ExamCandidateStatusEnum.NORMAL.getStatus(), newCandidateA.getStatus());
        ExamCandidateDO marker = candidateService.getCandidateByExaminationIdAndUserId(examinationId, MARKER_USER_ID);
        assertEquals(ExamCandidateStatusEnum.NORMAL.getStatus(), marker.getStatus());
        assertEquals(ExamPassStatusEnum.PENDING.getStatus(), marker.getPassStatus());
        assertEquals(0, marker.getAttemptCount());
        assertEquals(3, candidateService.getCandidateListByExaminationId(examinationId).size());
    }

    @Test
    public void testAddCandidateList_userInvalid() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 方法：用户不存在
        doThrow(exception(USER_NOT_EXISTS)).when(adminUserApi).validateUserList(anyCollection());

        // 调用，并断言异常：不插入考生
        assertServiceException(() -> candidateService.addCandidateList(new ExamCandidateAddReqVO()
                .setExaminationId(examinationId).setUserIds(Collections.singletonList(MARKER_USER_ID))), USER_NOT_EXISTS);
        // 断言：未插入考生
        assertNull(candidateService.getCandidateByExaminationIdAndUserId(examinationId, MARKER_USER_ID));
    }

    @Test
    public void testImportCandidateList_success() {
        // 准备参数：名单中只有 A
        Long examinationId = createExam(false, exam -> exam.setScopeUserIds(Collections.singletonList(USER_ID_A)));
        // mock 方法：额外包含两个没有账号、手机号的用户，不影响匹配
        List<AdminUserRespDTO> users = new ArrayList<>(
                adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()));
        users.add(new AdminUserRespDTO().setId(301L).setMobile(""));
        users.add(new AdminUserRespDTO().setId(302L).setMobile(""));
        when(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus())).thenReturn(users);

        // 调用：B 按账号（前后有空格），MARKER 按手机号，ADMIN 账号与手机号一致
        ExamCandidateImportRespVO respVO = candidateService.importCandidateList(examinationId, Arrays.asList(
                buildImportVO(" user102 ", null), buildImportVO("", "15600000201"),
                buildImportVO("user1", "15600000001")));
        // 断言
        assertEquals(Arrays.asList("用户102（user102）", "用户201（user201）", "用户1（user1）"), respVO.getCreateNames());
        assertEquals(Collections.emptyList(), respVO.getSkipNames());
        assertEquals(Collections.emptyMap(), respVO.getFailureNames());
        assertEquals(4, candidateService.getCandidateListByExaminationId(examinationId).size());
        ExamCandidateDO marker = candidateService.getCandidateByExaminationIdAndUserId(examinationId, MARKER_USER_ID);
        assertEquals(ExamCandidateStatusEnum.NORMAL.getStatus(), marker.getStatus());
        assertEquals(ExamPassStatusEnum.PENDING.getStatus(), marker.getPassStatus());
    }

    @Test
    public void testImportCandidateList_failure() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});
        // mock 方法：MARKER 已禁用，不在启用的用户列表中
        List<AdminUserRespDTO> users = filterList(
                adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus()),
                user -> !MARKER_USER_ID.equals(user.getId()));
        when(adminUserApi.getUserListByStatus(CommonStatusEnum.ENABLE.getStatus())).thenReturn(users);

        // 调用：账号与手机号冲突、用户已禁用、用户不存在、空行、只填写姓名
        ExamCandidateImportRespVO respVO = candidateService.importCandidateList(examinationId, Arrays.asList(
                buildImportVO("user1", "15600000101"), buildImportVO("user201", null),
                buildImportVO(null, "15699999999"), new ExamCandidateImportExcelVO(),
                new ExamCandidateImportExcelVO().setNickname("张三")));
        // 断言：空行跳过，但仍占用行号
        Map<String, String> failureNames = new HashMap<>();
        failureNames.put("第 2 行（user1）", "登录账号与手机号不匹配同一用户");
        failureNames.put("第 3 行（user201）", "用户不存在或已禁用");
        failureNames.put("第 4 行（15699999999）", "用户不存在或已禁用");
        failureNames.put("第 6 行", "登录账号和手机号不能同时为空");
        assertEquals(failureNames, respVO.getFailureNames());
        assertEquals(Collections.emptyList(), respVO.getCreateNames());
        assertEquals(Collections.emptyList(), respVO.getSkipNames());
        assertEquals(2, candidateService.getCandidateListByExaminationId(examinationId).size());
    }

    @Test
    public void testImportCandidateList_skip() {
        // 准备参数：A、B 已在名单中
        Long examinationId = createExam(false, exam -> {});

        // 调用：A 已在名单中，MARKER 在文件内重复
        ExamCandidateImportRespVO respVO = candidateService.importCandidateList(examinationId, Arrays.asList(
                buildImportVO("user101", null), buildImportVO("user201", null),
                buildImportVO(null, "15600000201")));
        // 断言
        assertEquals(Collections.singletonList("用户201（user201）"), respVO.getCreateNames());
        assertEquals(Arrays.asList("用户101（user101）", "用户201（user201）"), respVO.getSkipNames());
        assertEquals(Collections.emptyMap(), respVO.getFailureNames());
        assertEquals(3, candidateService.getCandidateListByExaminationId(examinationId).size());
    }

    @Test
    public void testImportCandidateList_restore() {
        // 准备参数：A 已移出
        Long examinationId = createExam(false, exam -> {});
        ExamCandidateDO candidateA = candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A);
        candidateService.removeCandidate(candidateA.getId(), "移出");

        // 调用
        ExamCandidateImportRespVO respVO = candidateService.importCandidateList(examinationId,
                Collections.singletonList(buildImportVO("user101", null)));
        // 断言：原地恢复，编号不变
        assertEquals(Collections.singletonList("用户101（user101）"), respVO.getCreateNames());
        assertEquals(Collections.emptyList(), respVO.getSkipNames());
        ExamCandidateDO newCandidateA = candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(candidateA.getId(), newCandidateA.getId());
        assertEquals(ExamCandidateStatusEnum.NORMAL.getStatus(), newCandidateA.getStatus());
    }

    @Test
    public void testImportCandidateList_empty() {
        // 准备参数
        Long examinationId = createExam(false, exam -> {});

        // 调用，并断言异常
        assertServiceException(() -> candidateService.importCandidateList(examinationId, Collections.emptyList()),
                CANDIDATE_IMPORT_LIST_IS_EMPTY);
    }

    private static ExamCandidateImportExcelVO buildImportVO(String username, String mobile) {
        return new ExamCandidateImportExcelVO().setUsername(username).setMobile(mobile);
    }

    @Test
    public void testSyncCandidateList_notRestoreRemoved() {
        // 准备参数：A 已移出
        Long examinationId = createExam(false, exam -> {});
        ExamCandidateDO candidateA = candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A);
        candidateService.removeCandidate(candidateA.getId(), "移出");

        // 调用，并断言：已移出的考生是管理员的明确操作，同步时不自动恢复
        assertEquals(0, candidateService.syncCandidateList(examinationId));
        assertEquals(ExamCandidateStatusEnum.REMOVED.getStatus(),
                candidateService.getCandidate(candidateA.getId()).getStatus());
    }

    private Long createBank(String name, boolean practiceEnabled) {
        ExamBankDO bank = new ExamBankDO().setCategoryId(0L).setName(name).setPracticeEnabled(practiceEnabled)
                .setPracticeDeptIds(new ArrayList<>()).setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMapper.insert(bank);
        return bank.getId();
    }

    private ExamQuestionDO createQuestion(Long bankId, ExamQuestionTypeEnum type, ExamQuestionDO.StandardAnswer answer,
                                          ExamQuestionDO.ScoreRule rule) {
        boolean choice = type == ExamQuestionTypeEnum.SINGLE || type == ExamQuestionTypeEnum.MULTIPLE;
        ExamQuestionDO question = new ExamQuestionDO().setBankId(bankId).setKnowledgeId(0L).setType(type.getType())
                .setDifficulty(2).setStem(type.getName() + "____和____").setStandardAnswer(answer).setScoreRule(rule)
                .setOptions(choice ? Arrays.asList(new ExamQuestionDO.Option("A", "选项一"),
                        new ExamQuestionDO.Option("B", "选项二"), new ExamQuestionDO.Option("C", "选项三")) : null)
                .setAnalysis("机密解析").setAllowAttachment(false)
                .setDefaultScore(new BigDecimal("2")).setStatus(CommonStatusEnum.ENABLE.getStatus());
        questionMapper.insert(question);
        return question;
    }

    /**
     * 新增并发布试卷：单选、多选、填空依次为 2、4、4 分，简答 10 分可选
     */
    private Long createPaper(boolean withEssay) {
        Long paperId = paperService.createPaper(new ExamPaperSaveReqVO().setName("试卷").setSuggestMinutes(60));
        List<ExamPaperComposeSaveReqVO.Question> questions = new ArrayList<>();
        questions.add(buildPaperQuestion(single, "2"));
        questions.add(buildPaperQuestion(multiple, "4"));
        questions.add(buildPaperQuestion(blank, "4"));
        if (withEssay) {
            questions.add(buildPaperQuestion(essay, "10"));
        }
        paperService.updatePaperCompose(new ExamPaperComposeSaveReqVO().setId(paperId)
                .setSections(Collections.singletonList(new ExamPaperComposeSaveReqVO.Section().setKey("s1")
                        .setTitle("大题").setMode(ExamPaperModeEnum.FIXED.getMode())))
                .setRules(new ArrayList<>()).setQuestions(questions));
        paperService.publishPaper(paperId);
        return paperId;
    }

    private ExamPaperComposeSaveReqVO.Question buildPaperQuestion(ExamQuestionDO question, String score) {
        return new ExamPaperComposeSaveReqVO.Question().setSectionKey("s1").setQuestionId(question.getId())
                .setScore(new BigDecimal(score));
    }

    /**
     * 新增并发布考试；考生为 A、B，默认进行中、出分即显、答案出分后可见
     */
    private Long createExam(boolean withEssay, Consumer<ExamExaminationSaveReqVO> consumer) {
        ExamExaminationSaveReqVO reqVO = buildExamSaveReqVO(createPaper(withEssay), withEssay);
        consumer.accept(reqVO);
        Long examinationId = examService.createExam(reqVO);
        examService.publishExam(examinationId);
        return examinationId;
    }

    private ExamExaminationSaveReqVO buildExamSaveReqVO(Long paperId, boolean withEssay) {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        return new ExamExaminationSaveReqVO().setName("考试").setCategoryId(0L).setPaperId(paperId)
                .setStartTime(now.minusMinutes(10)).setEndTime(now.plusHours(2)).setDurationMinutes(60)
                .setLateLimitMinutes(0).setMinSubmitMinutes(0).setPassScore(new BigDecimal(withEssay ? "12" : "6"))
                .setMaxAttempts(1).setScoreStrategy(ExamScoreStrategyEnum.HIGHEST.getStrategy())
                .setScopeType(ExamScopeTypeEnum.USER.getType())
                .setScopeUserIds(Arrays.asList(USER_ID_A, USER_ID_B))
                .setPasswordRequired(false).setMarkerUserIds(Collections.singletonList(MARKER_USER_ID))
                .setAnonymousMark(false).setAntiCheatConfig(new ExamExaminationDO.AntiCheatConfig().setShuffleQuestion(false)
                        .setShuffleOption(false).setMaxSwitchCount(0).setSingleSession(true))
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.IMMEDIATE.getType())
                .setStandardAnswerVisibleType(ExamStandardAnswerVisibleTypeEnum.AFTER_SCORE.getType());
    }

    private Long startAnswer(Long examinationId, Long userId) {
        return answerService.startAnswer(new ExamPortalAnswerStartReqVO().setExaminationId(examinationId), USER_IP, userId);
    }

    private String enterAnswer(Long answerId, Long userId) {
        ExamPortalAnswerEnterReqVO reqVO = new ExamPortalAnswerEnterReqVO();
        reqVO.setAnswerId(answerId);
        return answerService.enterAnswer(reqVO, userId).getSessionToken();
    }

    private ExamPortalAnswerItemReqVO buildAnswer(Long answerId, ExamQuestionDO question, String... userAnswer) {
        return new ExamPortalAnswerItemReqVO().setId(getAnswerQuestion(answerId, question).getId())
                .setUserAnswer(Arrays.asList(userAnswer)).setFlagged(false);
    }

    private ExamAnswerQuestionDO getAnswerQuestion(Long answerId, ExamQuestionDO question) {
        return convertMap(answerQuestionMapper.selectListByAnswerId(answerId),
                ExamAnswerQuestionDO::getQuestionId).get(question.getId());
    }

    private ExamPortalAnswerSaveReqVO buildSaveReqVO(Long answerId, String sessionToken, ExamPortalAnswerItemReqVO... items) {
        ExamPortalAnswerSaveReqVO reqVO = new ExamPortalAnswerSaveReqVO();
        reqVO.setItems(Arrays.asList(items));
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    private ExamPortalAnswerBaseReqVO buildBaseReqVO(Long answerId, String sessionToken) {
        ExamPortalAnswerBaseReqVO reqVO = new ExamPortalAnswerBaseReqVO();
        reqVO.setAnswerId(answerId);
        reqVO.setSessionToken(sessionToken);
        return reqVO;
    }

    /**
     * 开考、作答并交卷：单选、多选答对，填空只答对第 1 空，客观题得 8 分
     */
    private Long submitAnswer(Long examinationId, Long userId, boolean withEssay) {
        Long answerId = startAnswer(examinationId, userId);
        String sessionToken = enterAnswer(answerId, userId);
        List<ExamPortalAnswerItemReqVO> items = new ArrayList<>();
        items.add(buildAnswer(answerId, single, "A"));
        items.add(buildAnswer(answerId, multiple, "B", "A"));
        items.add(buildAnswer(answerId, blank, "甲", "错误"));
        if (withEssay) {
            items.add(buildAnswer(answerId, essay, "我的作答"));
        }
        answerService.saveAnswerList(buildSaveReqVO(answerId, sessionToken,
                items.toArray(new ExamPortalAnswerItemReqVO[0])), userId);
        answerService.submitAnswer(buildBaseReqVO(answerId, sessionToken), userId);
        return answerId;
    }

}
