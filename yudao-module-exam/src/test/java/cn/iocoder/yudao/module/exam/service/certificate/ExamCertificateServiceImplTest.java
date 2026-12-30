package cn.iocoder.yudao.module.exam.service.certificate;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateIssueRespVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificatePendingUserPageReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.certificate.ExamCertificateRevokeReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.certificate.vo.template.ExamCertificateTemplateSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.exam.vo.exam.ExamExaminationSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.mark.vo.ExamMarkAdjustReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperComposeSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.paper.vo.ExamPaperSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerBaseReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerEnterReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerItemReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerSaveReqVO;
import cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer.ExamPortalAnswerStartReqVO;
import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerQuestionDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.certificate.ExamCertificateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.dal.mysql.answer.ExamAnswerQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.certificate.ExamCertificateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.question.ExamQuestionMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.dal.redis.no.ExamNoRedisDAO;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateBackgroundEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateIssueTypeEnum;
import cn.iocoder.yudao.module.exam.enums.certificate.ExamCertificateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScopeTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreStrategyEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamPassStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamScoreVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamStandardAnswerVisibleTypeEnum;
import cn.iocoder.yudao.module.exam.enums.paper.ExamPaperModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamPartialScoreModeEnum;
import cn.iocoder.yudao.module.exam.enums.question.ExamQuestionTypeEnum;
import cn.iocoder.yudao.module.exam.framework.pdf.core.ExamCertificatePdfRenderer;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerService;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationService;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkService;
import cn.iocoder.yudao.module.exam.service.mark.ExamMarkServiceImpl;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperService;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * {@link ExamCertificateServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration(TransactionAutoConfiguration.class) // 开启事务，使 @Transactional 与 TransactionTemplate 生效
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class, ExamCertificateServiceImpl.class,
        ExamCertificateTemplateServiceImpl.class, ExamMarkServiceImpl.class, ExamNoRedisDAO.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamCertificateServiceImplTest extends BaseDbAndRedisUnitTest {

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
    @Resource
    private StringRedisTemplate stringRedisTemplate;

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
    private ExamCertificatePdfRenderer certificatePdfRenderer;

    /**
     * 单选、多选、填空、简答各 1 题；依次为 2、4、4、10 分
     */
    private ExamQuestionDO single;
    private ExamQuestionDO multiple;
    private ExamQuestionDO blank;
    private ExamQuestionDO essay;

    @Resource
    private ExamCertificateServiceImpl certificateService;
    @Resource
    private ExamCertificateTemplateService certificateTemplateService;
    @Resource
    private ExamCandidateService candidateService;
    @Resource
    private ExamMarkService markService;

    @Resource
    private ExamCertificateMapper certificateMapper;

    private Long templateId;

    @BeforeEach
    public void setUp() {
        // mock 方法：部门；default 方法调用真实实现，基于 getChildDeptList 计算
        lenient().when(deptApi.getSelfAndChildDeptIdList(anyCollection())).thenCallRealMethod();

        // mock 方法：用户
        Map<Long, AdminUserRespDTO> userMap = new HashMap<>();
        for (Long userId : Arrays.asList(ADMIN_USER_ID, USER_ID_A, USER_ID_B, MARKER_USER_ID)) {
            AdminUserRespDTO user = new AdminUserRespDTO();
            user.setId(userId);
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
        // 租户：证书编号按租户自增
        TenantContextHolder.setTenantId(1L);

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

        // mock 数据：证书模板
        templateId = certificateTemplateService.createCertificateTemplate(buildTemplate());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
        Set<String> keys = stringRedisTemplate.keys("exam:*");
        if (keys != null && !keys.isEmpty()) {
            stringRedisTemplate.delete(keys);
        }
    }

    @Test
    public void testCreateCertificateByAuto() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));

        // 调用：及格后自动颁发
        submitAnswer(examinationId, USER_ID_A, false);
        // 断言：到期当天 23:59:59 前有效
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertTrue(certificate.getCertificateNo().matches("SAFE\\d{14}"), certificate.getCertificateNo());
        assertEquals(ExamCertificateIssueTypeEnum.AUTO.getType(), certificate.getIssueType());
        assertEquals(certificate.getIssueTime().toLocalDate().plusDays(30).atTime(LocalTime.of(23, 59, 59)),
                certificate.getExpireTime());
        assertEquals("芋道科技", certificate.getTemplateSnapshot().getOrganizationName());

        // 调用，并断言：重复颁发时跳过
        certificateService.createCertificateByAuto(examService.getExam(examinationId),
                candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A));
        assertEquals(1L, certificateMapper.selectCount());
    }

    @Test
    public void testCreateCertificateByAuto_scoreNotVisible() {
        // 准备参数：手动公布成绩
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId)
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCandidateDO candidate = candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals(ExamPassStatusEnum.PASSED.getStatus(), candidate.getPassStatus());

        // 调用，并断言：成绩未公布时跳过，不透露是否及格
        certificateService.createCertificateByAuto(examService.getExam(examinationId), candidate);
        assertEquals(0L, certificateMapper.selectCount());
    }

    @Test
    public void testCreateCertificateByAuto_answerScorePublished() {
        // 准备参数：手动公布成绩；A、B 都及格
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId)
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        submitAnswer(examinationId, USER_ID_B, false);

        // 调用：单份公布 A 的成绩；重复公布时不会重复颁发
        markService.publishAnswerScore(answerId);
        markService.publishAnswerScore(answerId);
        // 断言：只给 A 颁发
        assertNotNull(certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A));
        assertEquals(1L, certificateMapper.selectCount());

        // 调用，并断言：之后公布整场成绩时，只补发 B
        examService.publishExamScore(examinationId);
        assertEquals(2L, certificateMapper.selectCount());
    }

    @Test
    public void testCreateCertificateListByExaminationId() {
        // 准备参数：手动公布成绩；A 及格，B 没有参加考试
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId)
                .setScoreVisibleType(ExamScoreVisibleTypeEnum.MANUAL.getType()));
        submitAnswer(examinationId, USER_ID_A, false);
        assertEquals(0L, certificateMapper.selectCount());

        // 调用：公布成绩时，为已及格的考生批量颁发
        examService.publishExamScore(examinationId);
        // 断言：只给 A 颁发
        assertNotNull(certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A));
        assertEquals(1L, certificateMapper.selectCount());

        // 调用，并断言：重复执行时跳过
        certificateService.createCertificateListByExaminationId(examinationId);
        assertEquals(1L, certificateMapper.selectCount());
    }

    @Test
    public void testRevokeAndReissue_twice() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        ExamCertificateRevokeReqVO revokeReqVO = new ExamCertificateRevokeReqVO().setId(certificate.getId())
                .setReason("信息有误");

        // 调用，并断言异常：生效的证书不能补发
        assertServiceException(() -> certificateService.reissueCertificate(certificate.getId()),
                CERTIFICATE_STATUS_CHANGED);
        for (int i = 0; i < 2; i++) {
            // 调用，并断言：吊销；自动颁发、手动颁发都不会恢复已吊销的证书
            certificateService.revokeCertificate(revokeReqVO);
            assertServiceException(() -> certificateService.revokeCertificate(revokeReqVO),
                    CERTIFICATE_STATUS_CHANGED);
            certificateService.createCertificateByAuto(examService.getExam(examinationId),
                    candidateService.getCandidateByExaminationIdAndUserId(examinationId, USER_ID_A));
            assertEquals(ExamCertificateStatusEnum.REVOKED.getStatus(),
                    certificateMapper.selectById(certificate.getId()).getStatus());
            // 调用，并断言：补发；模板改为永久有效后，到期时间清空，编号不变
            certificateTemplateService.updateCertificateTemplate(
                    buildTemplate().setId(templateId).setValidDays(0).setOrganizationName("新的机构" + i));
            certificateService.reissueCertificate(certificate.getId());
            ExamCertificateDO newCertificate = certificateMapper.selectById(certificate.getId());
            assertEquals(ExamCertificateStatusEnum.VALID.getStatus(), newCertificate.getStatus());
            assertEquals(certificate.getCertificateNo(), newCertificate.getCertificateNo());
            assertEquals("新的机构" + i, newCertificate.getTemplateSnapshot().getOrganizationName());
            assertNull(newCertificate.getExpireTime());
            assertEquals("信息有误", newCertificate.getRevokeReason());
        }
        assertEquals(1L, certificateMapper.selectCount());
    }

    @Test
    public void testReissueCertificate_userDeleted() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertEquals("用户" + USER_ID_A, certificate.getUserName());
        assertEquals(10L, certificate.getDeptId());
        certificateService.revokeCertificate(new ExamCertificateRevokeReqVO().setId(certificate.getId())
                .setReason("信息有误"));
        // mock 方法：用户已删除
        when(adminUserApi.getUser(USER_ID_A)).thenReturn(null);

        // 调用，并断言异常：用户已删除，不能补发
        assertServiceException(() -> certificateService.reissueCertificate(certificate.getId()),
                CANDIDATE_USER_INVALID);
        // 断言：证书仍为已吊销
        assertEquals(ExamCertificateStatusEnum.REVOKED.getStatus(),
                certificateMapper.selectById(certificate.getId()).getStatus());
    }

    @Test
    public void testIssueCertificateList_userDeleted() {
        // 准备参数：发布时没有模板，因此没有自动颁发
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        updateExamTemplate(examinationId);
        // mock 方法：用户已删除
        when(adminUserApi.getUser(USER_ID_A)).thenReturn(null);
        when(adminUserApi.getUserMap(anyCollection())).thenReturn(Collections.emptyMap());

        // 调用
        ExamCertificateIssueRespVO respVO = certificateService.issueCertificateList(new ExamCertificateIssueReqVO()
                .setExaminationId(examinationId).setUserIds(Collections.singletonList(USER_ID_A)));
        // 断言：返回失败原因，没有插入证书
        assertEquals(0, respVO.getSuccessCount());
        assertEquals(Collections.singletonList(USER_ID_A + "：" + CANDIDATE_USER_INVALID.getMsg()), respVO.getFailures());
        assertEquals(0L, certificateMapper.selectCount());
    }

    @Test
    public void testIssueCertificateList() {
        // 准备参数：发布时没有模板；B 没有参加考试
        Long examinationId = createExam(false, exam -> {});
        submitAnswer(examinationId, USER_ID_A, false);
        ExamCertificateIssueReqVO reqVO = new ExamCertificateIssueReqVO().setExaminationId(examinationId)
                .setUserIds(Arrays.asList(USER_ID_A, USER_ID_B));

        // 调用，并断言异常：考试没有关联模板
        assertServiceException(() -> certificateService.issueCertificateList(reqVO), CERTIFICATE_EXAM_NO_TEMPLATE);

        // 准备参数：关联模板
        updateExamTemplate(examinationId);
        ExamCertificatePendingUserPageReqVO pageReqVO = new ExamCertificatePendingUserPageReqVO().setExaminationId(examinationId);
        assertEquals(1L, candidateService.getCandidatePageByNoCertificate(pageReqVO).getTotal());

        // 调用
        ExamCertificateIssueRespVO respVO = certificateService.issueCertificateList(reqVO);
        // 断言：B 失败，不影响 A
        assertEquals(1, respVO.getSuccessCount());
        assertEquals(1, respVO.getFailures().size());
        assertEquals(0L, candidateService.getCandidatePageByNoCertificate(pageReqVO).getTotal());

        // 调用，并断言：重复颁发时跳过
        assertEquals(1, certificateService.issueCertificateList(reqVO).getSkipCount());
    }

    private void updateExamTemplate(Long examinationId) {
        ExamExaminationDO exam = examService.getExam(examinationId);
        examService.updateExam(buildExamSaveReqVO(exam.getPaperId(), false).setId(examinationId)
                .setStartTime(exam.getStartTime()).setEndTime(exam.getEndTime())
                .setCertificateTemplateId(templateId));
    }

    @Test
    public void testAdjustScore_autoIssue() {
        // 准备参数：客观题得 8 分，及格分 10 分，不及格，因此没有颁发证书
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId)
                .setPassScore(new BigDecimal("10")));
        Long answerId = submitAnswer(examinationId, USER_ID_A, false);
        assertNull(certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A));

        // 调用：填空题调为满分，总分 10 分，变为及格
        ExamAnswerQuestionDO question = getAnswerQuestion(answerId, blank);
        markService.adjustScore(new ExamMarkAdjustReqVO().setAnswerId(answerId).setId(question.getId())
                .setScore(new BigDecimal("4")).setReason("复核"), ADMIN_USER_ID);
        // 断言：自动颁发证书
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        assertNotNull(certificate);
        assertEquals(ExamCertificateStatusEnum.VALID.getStatus(), certificate.getStatus());
        assertEquals(ExamCertificateIssueTypeEnum.AUTO.getType(), certificate.getIssueType());
        assertEquals(0, new BigDecimal("10").compareTo(certificate.getFinalScore()));
    }

    @Test
    public void testDownloadUserCertificatePdf() throws IOException {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        Long id = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A).getId();
        // mock 方法
        byte[] content = new byte[]{1, 2, 3};
        when(certificatePdfRenderer.render(any(), any())).thenReturn(content);
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用，并断言
        certificateService.downloadUserCertificatePdf(id, USER_ID_A, response);
        assertArrayEquals(content, response.getContentAsByteArray());

        // 调用，并断言异常：不能下载其他人的证书
        assertServiceException(() -> certificateService.downloadUserCertificatePdf(id, USER_ID_B, response),
                CERTIFICATE_NOT_EXISTS);

        // 调用，并断言异常：已吊销
        certificateService.revokeCertificate(new ExamCertificateRevokeReqVO().setId(id).setReason("原因"));
        assertServiceException(() -> certificateService.downloadUserCertificatePdf(id, USER_ID_A, response),
                CERTIFICATE_REVOKED);
        assertServiceException(() -> certificateService.downloadCertificatePdf(id, response), CERTIFICATE_REVOKED);
    }

    @Test
    public void testDownloadCertificateZip() throws IOException {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        MockHttpServletResponse response = new MockHttpServletResponse();

        // 调用，并断言异常：没有可以下载的证书
        assertServiceException(() -> certificateService.downloadCertificateZip(examinationId, null, response),
                CERTIFICATE_ZIP_EMPTY);

        // 准备参数：两名考生都有证书，其中一名的姓名包含特殊字符
        submitAnswer(examinationId, USER_ID_A, false);
        submitAnswer(examinationId, USER_ID_B, false);
        ExamCertificateDO certificate = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        ExamCertificateDO updateObj = new ExamCertificateDO().setId(certificate.getId()).setUserName("张/三..\\");
        certificateMapper.updateById(updateObj);
        // mock 方法
        when(certificatePdfRenderer.render(any(), any())).thenReturn(new byte[]{1});

        // 调用
        certificateService.downloadCertificateZip(examinationId, null, response);
        // 断言：文件名不包含目录分隔符
        List<String> names = new ArrayList<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(response.getContentAsByteArray()))) {
            for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                names.add(entry.getName());
            }
        }
        assertEquals(2, names.size());
        assertTrue(names.contains("张三.." + "_" + certificate.getCertificateNo() + ".pdf"), names.toString());
    }

    @Test
    public void testDownloadCertificateZip_renderFailed() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        MockHttpServletResponse response = new MockHttpServletResponse();
        // mock 方法
        doThrow(new IllegalStateException("字体不可用")).when(certificatePdfRenderer).render(any(), any());

        // 调用，并断言异常：连续调用 3 次，每次失败后都释放名额
        for (int i = 0; i < 3; i++) {
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> certificateService.downloadCertificateZip(examinationId, null, response));
            assertEquals("字体不可用", ex.getMessage());
        }
    }

    @Test
    public void testGetCertificatePage_expireTime() {
        // 准备参数
        Long examinationId = createExam(false, exam -> exam.setCertificateTemplateId(templateId));
        submitAnswer(examinationId, USER_ID_A, false);
        submitAnswer(examinationId, USER_ID_B, false);
        ExamCertificateDO certificateA = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_A);
        ExamCertificateDO updateObjA = new ExamCertificateDO().setId(certificateA.getId())
                .setExpireTime(LocalDateTime.now().minusDays(1));
        certificateMapper.updateById(updateObjA);
        ExamCertificateDO certificateB = certificateMapper.selectByExaminationIdAndUserId(examinationId, USER_ID_B);
        ExamCertificateDO updateObjB = new ExamCertificateDO().setId(certificateB.getId())
                .setExpireTime(LocalDateTime.now().plusDays(5));
        certificateMapper.updateById(updateObjB);

        // 调用，并断言：按到期时间的范围筛选
        LocalDateTime now = LocalDateTime.now();
        List<ExamCertificateDO> certificates = certificateService.getCertificatePage(new ExamCertificatePageReqVO()
                .setExpireTime(new LocalDateTime[]{now, now.plusDays(30)})).getList();
        assertEquals(Collections.singletonList(USER_ID_B), convertList(certificates, ExamCertificateDO::getUserId));
        certificates = certificateService.getCertificatePage(new ExamCertificatePageReqVO()
                .setExpireTime(new LocalDateTime[]{now.minusDays(30), now})).getList();
        assertEquals(Collections.singletonList(USER_ID_A), convertList(certificates, ExamCertificateDO::getUserId));
        assertEquals(1L, certificateService.getExpiringCertificateCount());

        // 调用，并断言：30 天边界当日刚颁发的 validDays = 30 证书应命中 30 天内到期
        updateObjB = new ExamCertificateDO().setId(certificateB.getId())
                .setExpireTime(LocalDateTime.now().toLocalDate().plusDays(30).atTime(23, 59, 59));
        certificateMapper.updateById(updateObjB);
        assertEquals(1L, certificateService.getExpiringCertificateCount());
    }

    @Test
    public void testDeleteCertificateTemplate_used() {
        // 准备参数：已被考试使用
        createExam(false, exam -> exam.setCertificateTemplateId(templateId));

        // 调用，并断言异常
        assertServiceException(() -> certificateTemplateService.deleteCertificateTemplate(templateId),
                CERTIFICATE_TEMPLATE_USED, 1L);
    }

    private ExamCertificateTemplateSaveReqVO buildTemplate() {
        return new ExamCertificateTemplateSaveReqVO().setName("模板").setOrganizationName("芋道科技")
                .setBackgroundKey(ExamCertificateBackgroundEnum.CLASSIC.getKey()).setNoPrefix("SAFE").setValidDays(30)
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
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
