package cn.iocoder.yudao.module.exam.service.favorite;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.exam.dal.dataobject.bank.ExamBankDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamCandidateDO;
import cn.iocoder.yudao.module.exam.dal.dataobject.exam.ExamExaminationDO;
import cn.iocoder.yudao.module.exam.dal.mysql.bank.ExamBankMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamCandidateMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.exam.ExamExaminationMapper;
import cn.iocoder.yudao.module.exam.dal.mysql.favorite.ExamUserFavoriteMapper;
import cn.iocoder.yudao.module.exam.dal.redis.answer.ExamAnswerAudioRedisDAO;
import cn.iocoder.yudao.module.exam.enums.exam.ExamCandidateStatusEnum;
import cn.iocoder.yudao.module.exam.enums.exam.ExamExaminationStatusEnum;
import cn.iocoder.yudao.module.exam.enums.favorite.ExamFavoriteBizTypeEnum;
import cn.iocoder.yudao.module.exam.service.answer.ExamAnswerServiceImpl;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankDocumentService;
import cn.iocoder.yudao.module.exam.service.bank.ExamBankServiceImpl;
import cn.iocoder.yudao.module.exam.service.category.ExamCategoryServiceImpl;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateService;
import cn.iocoder.yudao.module.exam.service.certificate.ExamCertificateTemplateService;
import cn.iocoder.yudao.module.exam.service.exam.ExamCandidateServiceImpl;
import cn.iocoder.yudao.module.exam.service.exam.ExamExaminationServiceImpl;
import cn.iocoder.yudao.module.exam.service.paper.ExamPaperServiceImpl;
import cn.iocoder.yudao.module.exam.service.practice.ExamUserQuestionServiceImpl;
import cn.iocoder.yudao.module.exam.service.question.ExamQuestionServiceImpl;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import com.github.yulichang.autoconfigure.MybatisPlusJoinAutoConfiguration;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.transaction.TransactionAutoConfiguration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.exam.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ExamUserFavoriteServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@ImportAutoConfiguration({TransactionAutoConfiguration.class, // 开启事务，使 @Transactional 与 TransactionTemplate 生效
        MybatisPlusJoinAutoConfiguration.class}) // 支持联表查询；需要在 MyBatis Plus 之后加载，所以不放在 @Import 中
@Import({ExamCategoryServiceImpl.class, ExamBankServiceImpl.class, ExamQuestionServiceImpl.class,
        ExamPaperServiceImpl.class, ExamExaminationServiceImpl.class, ExamCandidateServiceImpl.class,
        ExamAnswerServiceImpl.class, ExamUserQuestionServiceImpl.class, ExamUserFavoriteServiceImpl.class,
        ExamAnswerAudioRedisDAO.class})
public class ExamUserFavoriteServiceImplTest extends BaseDbAndRedisUnitTest {

    private static final Long USER_ID_A = 101L;
    private static final Long USER_ID_B = 102L;
    private static final Integer EXAM = ExamFavoriteBizTypeEnum.EXAM.getType();
    private static final Integer BANK = ExamFavoriteBizTypeEnum.BANK.getType();

    @Resource
    private ExamUserFavoriteServiceImpl userFavoriteService;

    @Resource
    private ExamUserFavoriteMapper userFavoriteMapper;
    @Resource
    private ExamExaminationMapper examMapper;
    @Resource
    private ExamCandidateMapper candidateMapper;
    @Resource
    private ExamBankMapper bankMapper;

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

    @Test
    public void testUpdateFavorite_repeat() {
        // 准备参数
        Long examinationId = createExam(ExamExaminationStatusEnum.PUBLISHED, USER_ID_A);

        // 调用，并断言：收藏、取消交替执行 2 轮，不会冲突
        for (int i = 0; i < 2; i++) {
            userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId, true);
            assertEquals(Collections.singletonList(examinationId), userFavoriteService.getFavoriteBizIds(USER_ID_A, EXAM));
            userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId, false);
            assertTrue(userFavoriteService.getFavoriteBizIds(USER_ID_A, EXAM).isEmpty());
        }

        // 调用，并断言：重复取消、重复收藏，都不报错
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId, false);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId, true);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId, true);
        assertEquals(1L, userFavoriteMapper.selectCount());
    }

    @Test
    public void testUpdateFavorite_examNotAccessible() {
        // 准备参数
        Long examinationId = createExam(ExamExaminationStatusEnum.PUBLISHED, USER_ID_A);
        Long draftExaminationId = createExam(ExamExaminationStatusEnum.DRAFT, USER_ID_A);
        Long archivedExaminationId = createExam(ExamExaminationStatusEnum.ARCHIVED, USER_ID_A);

        // 调用，并断言异常：考试不存在、草稿、不是考生
        assertServiceException(() -> userFavoriteService.updateFavorite(USER_ID_A, EXAM, -1L, true), EXAM_NOT_EXISTS);
        assertServiceException(() -> userFavoriteService.updateFavorite(USER_ID_A, EXAM, draftExaminationId, true),
                EXAM_NOT_PUBLISHED);
        assertServiceException(() -> userFavoriteService.updateFavorite(USER_ID_B, EXAM, examinationId, true),
                CANDIDATE_NOT_EXISTS);
        // 断言：没有新增收藏
        assertEquals(0L, userFavoriteMapper.selectCount());

        // 调用，并断言：已归档的考试可以收藏
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, archivedExaminationId, true);
        assertEquals(1L, userFavoriteMapper.selectCount());
    }

    @Test
    public void testUpdateFavorite_bankNotAccessible() {
        // 准备参数：指定人员开放、未开放
        Long bankId = createBank(true, USER_ID_A);
        Long closedBankId = createBank(false, USER_ID_A);

        // 调用，并断言异常：未开放刷题、不在开放范围
        assertServiceException(() -> userFavoriteService.updateFavorite(USER_ID_A, BANK, closedBankId, true),
                PRACTICE_BANK_NOT_OPEN);
        assertServiceException(() -> userFavoriteService.updateFavorite(USER_ID_B, BANK, bankId, true),
                PRACTICE_BANK_NOT_OPEN);
        // 断言：没有新增收藏
        assertEquals(0L, userFavoriteMapper.selectCount());

        // 调用，并断言：收藏后关闭刷题，仍然允许取消收藏
        userFavoriteService.updateFavorite(USER_ID_A, BANK, bankId, true);
        bankMapper.updateById(new ExamBankDO().setId(bankId).setPracticeEnabled(false));
        userFavoriteService.updateFavorite(USER_ID_A, BANK, bankId, false);
        assertEquals(0L, userFavoriteMapper.selectCount());
    }

    @Test
    public void testGetFavoriteBizIds() {
        // 准备参数：依次收藏考试 1、考试 2，再重新收藏考试 1；题库不影响考试
        Long examinationId1 = createExam(ExamExaminationStatusEnum.PUBLISHED, USER_ID_A);
        Long examinationId2 = createExam(ExamExaminationStatusEnum.PUBLISHED, USER_ID_A);
        Long bankId = createBank(true, USER_ID_A);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId1, true);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId2, true);
        userFavoriteService.updateFavorite(USER_ID_A, BANK, bankId, true);
        assertEquals(Arrays.asList(examinationId2, examinationId1), userFavoriteService.getFavoriteBizIds(USER_ID_A, EXAM));

        // 调用，并断言：重新收藏后，排到最前
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId1, false);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId1, true);
        assertEquals(Arrays.asList(examinationId1, examinationId2), userFavoriteService.getFavoriteBizIds(USER_ID_A, EXAM));
        assertEquals(Collections.singletonList(bankId), userFavoriteService.getFavoriteBizIds(USER_ID_A, BANK));
        assertTrue(userFavoriteService.getFavoriteBizIds(USER_ID_B, EXAM).isEmpty());
    }

    @Test
    public void testGetFavoriteCountMap() {
        // 准备参数：考试 1 有 2 人收藏，考试 2 有 1 人收藏后取消，考试 3 有 1 人收藏
        Long examinationId1 = createExam(ExamExaminationStatusEnum.PUBLISHED, USER_ID_A, USER_ID_B);
        Long examinationId2 = createExam(ExamExaminationStatusEnum.PUBLISHED, USER_ID_A);
        Long examinationId3 = createExam(ExamExaminationStatusEnum.PUBLISHED, USER_ID_A);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId1, true);
        userFavoriteService.updateFavorite(USER_ID_B, EXAM, examinationId1, true);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId2, true);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId2, false);
        userFavoriteService.updateFavorite(USER_ID_A, EXAM, examinationId3, true);

        // 调用，并断言：只统计指定的考试
        Map<Long, Long> countMap = userFavoriteService.getFavoriteCountMap(EXAM, Arrays.asList(examinationId1, examinationId2));
        assertEquals(Collections.singletonMap(examinationId1, 2L), countMap);
        assertTrue(userFavoriteService.getFavoriteCountMap(EXAM, Collections.emptyList()).isEmpty());

        // 调用，并断言：统计全部考试，不包含题库
        Map<Long, Long> allCountMap = userFavoriteService.getFavoriteCountMapByBizType(EXAM);
        assertEquals(2, allCountMap.size());
        assertEquals(2L, allCountMap.get(examinationId1));
        assertEquals(1L, allCountMap.get(examinationId3));
        assertTrue(userFavoriteService.getFavoriteCountMapByBizType(BANK).isEmpty());
    }

    private Long createExam(ExamExaminationStatusEnum status, Long... userIds) {
        ExamExaminationDO exam = new ExamExaminationDO().setName("考试").setPaperId(1L).setStatus(status.getStatus())
                .setStartTime(LocalDateTime.now().minusHours(1)).setEndTime(LocalDateTime.now().plusHours(1));
        examMapper.insert(exam);
        for (Long userId : userIds) {
            candidateMapper.insert(new ExamCandidateDO().setExaminationId(exam.getId()).setUserId(userId)
                    .setStatus(ExamCandidateStatusEnum.NORMAL.getStatus()));
        }
        return exam.getId();
    }

    private Long createBank(boolean practiceEnabled, Long practiceUserId) {
        ExamBankDO bank = new ExamBankDO().setCategoryId(0L).setName("题库").setPracticeEnabled(practiceEnabled)
                .setPracticeUserIds(Collections.singletonList(practiceUserId))
                .setStatus(CommonStatusEnum.ENABLE.getStatus());
        bankMapper.insert(bank);
        return bank.getId();
    }

}
