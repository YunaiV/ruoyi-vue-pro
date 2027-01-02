package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaCreateBookingListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaCreateBookingListRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaCreateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaReconcileRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaUpdateListReqVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaUpdateListRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyAnswerDraftRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.answer.SurveyIpLimitRedisDAO;
import cn.iocoder.yudao.module.survey.dal.redis.survey.SurveyHttpOptionRedisDAO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.config.SurveyProperties;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerQueryServiceImpl;
import cn.iocoder.yudao.module.survey.service.ocr.SurveyOcrService;
import cn.iocoder.yudao.module.survey.service.statistics.SurveyStatisticsService;
import cn.iocoder.yudao.module.system.api.dept.DeptApi;
import cn.iocoder.yudao.module.system.api.dict.DictDataApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.hutool.core.date.DatePattern.PURE_DATE_FORMATTER;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * {@link SurveyOptionQuotaServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyOptionQuotaServiceImpl.class, SurveyAnswerQueryServiceImpl.class, SurveyAnswerDraftRedisDAO.class,
        SurveyIpLimitRedisDAO.class, SurveyProperties.class, SurveyTestData.TenantConfiguration.class,
        SurveyOptionSourceServiceImpl.class})
@MockitoBean(types = {SurveyStatisticsService.class, AdminUserApi.class, DeptApi.class, FileApi.class,
        SurveyRespondentService.class, SurveyHttpOptionRedisDAO.class, DictDataApi.class,
        SurveyOcrService.class})
public class SurveyOptionQuotaServiceImplTest extends BaseDbAndRedisUnitTest {

    @Resource
    private SurveyOptionQuotaServiceImpl optionQuotaService;

    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private PlatformTransactionManager transactionManager;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyService surveyService;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        setLoginUser(OWNER_ID);
        survey = buildSurvey(new SurveyDO.Collect()).setStatus(SurveyStatusEnum.PAUSED.getStatus());
        surveyMapper.insert(survey);
        when(permissionService.validateSurveyReadable(any(), any())).thenReturn(survey);
        when(permissionService.validateSurveyWritable(any(), any())).thenReturn(survey);
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey));
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testGetQuotaList() {
        // mock 数据
        optionQuotaMapper.insert(buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3));

        // 调用
        List<SurveyOptionQuotaRespVO> quotas = optionQuotaService.getQuotaList(survey.getId(), null, OWNER_ID);
        // 断言
        assertEquals(1, quotas.size());
        assertEquals(3, quotas.get(0).getUsedCount());
        assertEquals(5, quotas.get(0).getLimitCount());
        assertEquals(SurveyOptionQuotaTypeEnum.OPTION.getType(), quotas.get(0).getType());
        assertEquals("a", quotas.get(0).getItemKey());
        assertFalse(quotas.get(0).getRemoved());
        // 断言：只要求只读权限
        verify(permissionService).validateSurveyReadable(survey.getId(), OWNER_ID);
    }

    @Test
    public void testCreateQuotaList_success() {
        // mock 数据：已有 2 份选了甲
        createAnswer("q_radio", choice("a"));
        createAnswer("q_radio", choice("a"));
        // 准备参数
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item));

        // 调用
        optionQuotaService.createQuotaList(reqVO, OWNER_ID);
        // 断言：已占用数按已有答卷初始化
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectList();
        assertEquals(1, quotas.size());
        assertEquals("q_radio", quotas.get(0).getQuestionKey());
        assertEquals(SurveyOptionQuotaTypeEnum.OPTION.getType(), quotas.get(0).getType());
        assertEquals("a", quotas.get(0).getItemKey());
        assertEquals(2, quotas.get(0).getUsedCount());

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createQuotaList(reqVO, OWNER_ID), QUOTA_EXISTS);
        item.setItemKey("x");
        assertServiceException(() -> optionQuotaService.createQuotaList(reqVO, OWNER_ID), QUOTA_QUESTION_INVALID);
    }

    @Test
    public void testCreateQuotaList_lockSurvey() {
        // mock 方法：锁定问卷前，另一份答卷刚刚提交
        doAnswer(invocation -> {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            createAnswer("q_radio", choice("a"));
            return null;
        }).when(surveyService).lockSurvey(survey.getId());
        // 准备参数
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);

        // 调用
        optionQuotaService.createQuotaList(new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item)), OWNER_ID);
        // 断言：先锁定问卷，再统计已占用数，没有漏计
        assertEquals(1, optionQuotaMapper.selectList().get(0).getUsedCount());
        InOrder inOrder = inOrder(surveyService, permissionService);
        inOrder.verify(surveyService).lockSurvey(survey.getId());
        inOrder.verify(permissionService).validateSurveyWritable(survey.getId(), OWNER_ID);
    }

    @Test
    public void testCreateQuotaList_surveyDeleted() {
        // mock 方法：问卷已被删除
        when(permissionService.validateSurveyWritable(any(), any())).thenThrow(exception(SURVEY_NOT_EXISTS));
        // 准备参数
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item));

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createQuotaList(reqVO, OWNER_ID), SURVEY_NOT_EXISTS);
        // 断言：名额没有写入
        assertEquals(0, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList() {
        // 准备参数：明天起 2 天，每天 09:00 - 12:00，每段 1 小时
        SurveyOptionQuotaCreateBookingListReqVO reqVO = new SurveyOptionQuotaCreateBookingListReqVO()
                .setSurveyId(survey.getId()).setQuestionKey("q_booking").setStartDate(LocalDate.now().plusDays(1))
                .setEndDate(LocalDate.now().plusDays(2)).setWeekdays(SetUtils.asSet(1, 2, 3, 4, 5, 6, 7))
                .setStartTime(LocalTime.of(9, 0)).setEndTime(LocalTime.of(12, 0)).setIntervalMinutes(60)
                .setLimitCount(2);

        // 调用
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(reqVO, OWNER_ID);
        // 断言
        assertEquals(6, respVO.getCreated());

        // 调用：重复生成时跳过
        respVO = optionQuotaService.createBookingQuotaList(reqVO, OWNER_ID);
        // 断言
        assertEquals(0, respVO.getCreated());
        assertEquals(6, respVO.getSkipped());
    }

    @Test
    public void testCreateBookingQuotaList_sevenDays() {
        // 准备参数：明天起 7 天，每天 09:00 - 17:00，每段 5 分钟
        LocalDate today = LocalDate.now();
        SurveyOptionQuotaCreateBookingListReqVO reqVO = buildBookingReqVO(today.plusDays(1), today.plusDays(7),
                LocalTime.of(17, 0), 5);

        // 调用
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(reqVO, OWNER_ID);
        // 断言
        assertEquals(672, respVO.getCreated());
        assertEquals(0, respVO.getUpdated());
        assertEquals(0, respVO.getSkipped());
        assertEquals(672, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList_noLimit() {
        // 准备参数：20 天，每天 100 段，每段 5 分钟
        LocalDate today = LocalDate.now();
        SurveyOptionQuotaCreateBookingListReqVO reqVO = buildBookingReqVO(today.plusDays(1), today.plusDays(20),
                LocalTime.of(17, 20), 5);

        // 调用
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(reqVO, OWNER_ID);
        // 断言：不限制单次与单题的时段数量
        assertEquals(2000, respVO.getCreated());
        assertEquals(2000, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList_surveyDeleted() {
        // mock 方法：问卷已被删除
        when(permissionService.validateSurveyWritable(any(), any())).thenThrow(exception(SURVEY_NOT_EXISTS));
        // 准备参数
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        SurveyOptionQuotaCreateBookingListReqVO reqVO = buildBookingReqVO(tomorrow, tomorrow, LocalTime.of(12, 0), 60);

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createBookingQuotaList(reqVO, OWNER_ID), SURVEY_NOT_EXISTS);
        // 断言：时段没有写入
        assertEquals(0, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList_skipStarted() {
        // mock 数据：昨天与明天各有 1 个已存在的时段
        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDate tomorrow = yesterday.plusDays(2);
        SurveyOptionQuotaDO startedQuota = buildQuota(survey.getId(),
                buildBookingSlot(yesterday, "0900-1000"), 5, 0);
        SurveyOptionQuotaDO futureQuota = buildQuota(survey.getId(),
                buildBookingSlot(tomorrow, "0900-1000"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(startedQuota, futureQuota));
        // 准备参数：只选昨天与明天，每天 3 段，共 6 个
        SurveyOptionQuotaCreateBookingListReqVO reqVO = buildBookingReqVO(yesterday, tomorrow,
                LocalTime.of(12, 0), 60).setUpdateExisting(true)
                .setWeekdays(SetUtils.asSet(yesterday.getDayOfWeek().getValue(), tomorrow.getDayOfWeek().getValue()));

        // 调用
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(reqVO, OWNER_ID);
        // 断言：昨天的全部跳过，三项之和等于预览数量
        assertEquals(2, respVO.getCreated());
        assertEquals(1, respVO.getUpdated());
        assertEquals(3, respVO.getSkipped());
        // 断言：已开始的时段没有新增，也没有更新
        assertEquals(4, optionQuotaMapper.selectCount());
        assertEquals(5, optionQuotaMapper.selectById(startedQuota.getId()).getLimitCount());
        assertEquals(2, optionQuotaMapper.selectById(futureQuota.getId()).getLimitCount());
    }

    @Test
    public void testCreateBookingQuotaList_updateExisting() {
        // mock 数据：明天有 1 个已占用的时段、1 个空闲的时段
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        SurveyOptionQuotaDO usedQuota = buildQuota(survey.getId(), buildBookingSlot(tomorrow, "0900-1000"), 5, 3);
        SurveyOptionQuotaDO freeQuota = buildQuota(survey.getId(), buildBookingSlot(tomorrow, "1000-1100"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(usedQuota, freeQuota));

        // 调用：上限改为 2
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(
                buildBookingReqVO(tomorrow, tomorrow, LocalTime.of(12, 0), 60).setUpdateExisting(true), OWNER_ID);
        // 断言：新增 1 个，更新空闲的时段，已占用数超过上限的跳过
        assertEquals(1, respVO.getCreated());
        assertEquals(1, respVO.getUpdated());
        assertEquals(1, respVO.getSkipped());
        assertEquals(5, optionQuotaMapper.selectById(usedQuota.getId()).getLimitCount());
        assertEquals(2, optionQuotaMapper.selectById(freeQuota.getId()).getLimitCount());
    }

    @Test
    public void testCreateQuota_draft() {
        // mock 数据：从未发布的草稿
        createDraftSurvey();
        // 准备参数
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item));
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        SurveyOptionQuotaCreateBookingListReqVO bookingReqVO = buildBookingReqVO(tomorrow, tomorrow,
                LocalTime.of(12, 0), 60);

        // 调用
        optionQuotaService.createQuotaList(reqVO, OWNER_ID);
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(
                bookingReqVO, OWNER_ID);
        // 断言
        assertEquals(3, respVO.getCreated());
        assertEquals(4, optionQuotaMapper.selectCount());
    }

    @Test
    public void testUpdateAndDeleteQuota_used() {
        // mock 数据
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3);
        optionQuotaMapper.insert(quota);

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.deleteQuotaList(survey.getId(),
                Collections.singletonList(quota.getId()), OWNER_ID), QUOTA_USED_CANNOT_DELETE);

        // 调用：上限改为已占用数
        optionQuotaService.updateQuotaList(buildUpdateListReqVO(3, quota.getId()), OWNER_ID);
        // 断言
        assertEquals(3, optionQuotaMapper.selectById(quota.getId()).getLimitCount());
    }

    @Test
    public void testChangeQuota_noPermission() {
        // mock 数据
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 0);
        optionQuotaMapper.insert(quota);
        // mock 方法：没有读写权限
        when(permissionService.validateSurveyWritable(any(), any()))
                .thenThrow(exception(SURVEY_NO_PERMISSION));

        // 调用，并断言异常：修改、删除与校准都拒绝
        assertUpdateAndDeleteFail(quota, 10, SURVEY_NO_PERMISSION);
        assertServiceException(() -> optionQuotaService.reconcileQuotaList(survey.getId(), OWNER_ID),
                SURVEY_NO_PERMISSION);
    }

    @Test
    public void testUpdateAndDeleteQuota_success() {
        // mock 数据
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 0);
        optionQuotaMapper.insert(quota);

        // 调用：同时修改上限与满额策略
        optionQuotaService.updateQuotaList(buildUpdateListReqVO(2, quota.getId())
                .setFullStrategy(SurveyQuotaFullStrategyEnum.STOP_COLLECT.getStrategy()), OWNER_ID);
        // 断言
        SurveyOptionQuotaDO dbQuota = optionQuotaMapper.selectById(quota.getId());
        assertEquals(2, dbQuota.getLimitCount());
        assertEquals(SurveyQuotaFullStrategyEnum.STOP_COLLECT.getStrategy(), dbQuota.getFullStrategy());

        // 调用：只修改上限
        SurveyOptionQuotaUpdateListRespVO respVO = optionQuotaService.updateQuotaList(
                buildUpdateListReqVO(8, quota.getId()), OWNER_ID);
        // 断言：满额策略不变
        assertEquals(1, respVO.getUpdated());
        assertTrue(respVO.getConflicts().isEmpty());
        dbQuota = optionQuotaMapper.selectById(quota.getId());
        assertEquals(8, dbQuota.getLimitCount());
        assertEquals(SurveyQuotaFullStrategyEnum.STOP_COLLECT.getStrategy(), dbQuota.getFullStrategy());

        // 调用：删除
        optionQuotaService.deleteQuotaList(survey.getId(), Collections.singletonList(quota.getId()), OWNER_ID);
        // 断言
        assertEquals(0, optionQuotaMapper.selectCount());

        // 调用：重新设置同一个选项的名额
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);
        optionQuotaService.createQuotaList(new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item)), OWNER_ID);
        // 断言：逻辑删除的名额不影响重新添加
        assertEquals(1, optionQuotaMapper.selectCount());
    }

    @Test
    public void testUpdateQuotaList_conflict() {
        // mock 数据：甲已占用、乙空闲
        SurveyOptionQuotaDO usedQuota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3);
        SurveyOptionQuotaDO freeQuota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(usedQuota, freeQuota));

        // 调用
        SurveyOptionQuotaUpdateListRespVO respVO = optionQuotaService.updateQuotaList(
                buildUpdateListReqVO(2, usedQuota.getId(), freeQuota.getId()), OWNER_ID);
        // 断言：冲突的名额不更新，返回已占用数
        assertEquals(1, respVO.getConflicts().size());
        assertEquals("a", respVO.getConflicts().get(0).getItemKey());
        assertEquals(3, respVO.getConflicts().get(0).getUsedCount());
        assertEquals(5, optionQuotaMapper.selectById(usedQuota.getId()).getLimitCount());
        // 断言：没有冲突的正常更新
        assertEquals(1, respVO.getUpdated());
        assertEquals(2, optionQuotaMapper.selectById(freeQuota.getId()).getLimitCount());
    }

    @Test
    public void testUpdateQuotaList_notExists() {
        // mock 数据：其它问卷的名额
        SurveyOptionQuotaDO quota = buildQuota(survey.getId() + 1, SurveySlotKeyUtils.option("q_radio", "a"), 5, 0);
        optionQuotaMapper.insert(quota);

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.updateQuotaList(
                buildUpdateListReqVO(8, quota.getId()), OWNER_ID), QUOTA_NOT_EXISTS);
        // 断言：名额没有变化
        assertEquals(5, optionQuotaMapper.selectById(quota.getId()).getLimitCount());
    }

    @Test
    public void testReconcileQuotaList_success() {
        // mock 数据：甲实际 2 份、乙没有答卷、预约实际 1 份；作废的答卷不计入
        createAnswer("q_radio", choice("a"));
        createAnswer("q_radio", choice("a"));
        createAnswer("q_booking", map("date", "20990101", "slot", "0900-1000"));
        answerMapper.insert(buildAnswer(survey.getId(), "q_radio", choice("a"))
                .setStatus(SurveyAnswerStatusEnum.INVALID.getStatus()));
        SurveyOptionQuotaDO quotaA = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 0);
        SurveyOptionQuotaDO quotaB = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 5, 4);
        SurveyOptionQuotaDO booking = buildQuota(survey.getId(), SurveySlotKeyUtils.booking("q_booking", "20990101", "0900-1000"), 5, 1);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB, booking));

        // 调用
        List<SurveyOptionQuotaReconcileRespVO> changes = optionQuotaService.reconcileQuotaList(survey.getId(), OWNER_ID);
        // 断言
        assertEquals(2, changes.size());
        assertEquals("a", changes.get(0).getItemKey());
        assertEquals(0, changes.get(0).getBefore());
        assertEquals(2, changes.get(0).getAfter());
        assertEquals("b", changes.get(1).getItemKey());
        assertEquals(4, changes.get(1).getBefore());
        assertEquals(0, changes.get(1).getAfter());
        assertEquals(2, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(0, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());
        assertEquals(1, optionQuotaMapper.selectById(booking.getId()).getUsedCount());
    }

    @Test
    public void testReconcileQuotaList_collecting() {
        // mock 数据：已恢复收集
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 4);
        optionQuotaMapper.insert(quota);
        surveyMapper.updateById(new SurveyDO().setId(survey.getId())
                .setStatus(SurveyStatusEnum.COLLECTING.getStatus()));
        when(permissionService.validateSurveyReadable(any(), any())).thenReturn(
                surveyMapper.selectById(survey.getId()));
        when(permissionService.validateSurveyWritable(any(), any())).thenReturn(
                surveyMapper.selectById(survey.getId()));

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.reconcileQuotaList(survey.getId(), OWNER_ID),
                QUOTA_RECONCILE_NOT_PAUSED);
        // 断言：占用数没有被校准
        assertEquals(4, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testUpdateQuotaUsedCount_concurrently() throws Exception {
        // mock 数据
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 0);
        optionQuotaMapper.insert(quota);

        // 调用
        List<Throwable> errors = runConcurrently(12, index -> optionQuotaService.updateQuotaUsedCount(survey.getId(),
                buildSchema(), map("q_radio", choice("a")), Collections.emptyList(),
                Collections.singletonList(SurveySlotKeyUtils.option("q_radio", "a"))));
        // 断言：不超发
        assertEquals(7, errors.size());
        errors.forEach(error -> assertEquals(QUOTA_FULL.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(5, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testUpdateQuotaUsedCount_reverseOrderConcurrently() throws Exception {
        // mock 数据：甲、乙各 100 个
        SurveySlot slotA = SurveySlotKeyUtils.option("q_radio", "a");
        SurveySlot slotB = SurveySlotKeyUtils.option("q_radio", "b");
        SurveyOptionQuotaDO quotaA = buildQuota(survey.getId(), slotA, 100, 0);
        SurveyOptionQuotaDO quotaB = buildQuota(survey.getId(), slotB, 100, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));

        // 调用：一半按甲、乙，一半按乙、甲的顺序占用，各自在事务内执行
        List<Throwable> errors = runConcurrently(10, index -> new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                optionQuotaService.updateQuotaUsedCount(survey.getId(), buildSchema(), map("q_radio", choice("a")),
                        Collections.emptyList(),
                        index % 2 == 0 ? Arrays.asList(slotA, slotB) : Arrays.asList(slotB, slotA))));
        // 断言：内部统一排序，没有死锁，也没有漏计
        assertTrue(errors.isEmpty(), errors::toString);
        assertEquals(10, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(10, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());
    }

    @Test
    public void testUpdateQuotaUsedCount_diff() {
        // mock 数据：甲已满，已被本答卷占用；乙空闲
        SurveySlot slotA = SurveySlotKeyUtils.option("q_radio", "a");
        SurveySlot slotB = SurveySlotKeyUtils.option("q_radio", "b");
        SurveyOptionQuotaDO quotaA = buildQuota(survey.getId(), slotA, 1, 1);
        SurveyOptionQuotaDO quotaB = buildQuota(survey.getId(), slotB, 1, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));

        // 调用：由甲改为甲和乙
        optionQuotaService.updateQuotaUsedCount(survey.getId(), buildSchema(), map("q_radio", choice("a")),
                Collections.singletonList(slotA), Arrays.asList(slotA, slotB));
        // 断言：只处理差异，不因甲已满而失败
        assertEquals(1, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(1, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());

        // 调用：全部释放，另释放没有设置名额的丙
        optionQuotaService.updateQuotaUsedCount(survey.getId(), buildSchema(), map("q_radio", choice("a")),
                Arrays.asList(slotA, slotB, SurveySlotKeyUtils.option("q_radio", "c")), Collections.emptyList());
        // 断言
        assertEquals(0, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(0, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());
    }

    @Test
    public void testGetPublicQuotaList() {
        // mock 数据：甲已满、预约余 3 个、已删除的选项
        optionQuotaMapper.insertBatch(Arrays.asList(
                buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 5),
                buildQuota(survey.getId(), SurveySlotKeyUtils.booking("q_booking", "20990101", "0900-1000"), 5, 2),
                buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "removed"), 5, 0)));

        // 调用
        List<SurveyQuotaRespVO> quotas = optionQuotaService.getPublicQuotaList(survey.getId(), buildSchema());
        // 断言：选项默认不展示余量，预约默认展示；不返回已删除的选项
        assertEquals(2, quotas.size());
        Map<String, SurveyQuotaRespVO> quotaMap = convertMap(quotas, SurveyQuotaRespVO::getItemKey);
        assertTrue(quotaMap.get("a").getFull());
        assertNull(quotaMap.get("a").getRemain());
        assertFalse(quotaMap.get("20990101:0900-1000").getFull());
        assertFalse(quotaMap.get("20990101:0900-1000").getExpired());
        assertEquals(3, quotaMap.get("20990101:0900-1000").getRemain());
    }

    @Test
    public void testIsCollectStopped() {
        // mock 数据：甲已满，策略为禁选该项
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 5);
        optionQuotaMapper.insert(quota);

        // 调用，并断言：禁选不影响收集
        assertFalse(optionQuotaService.isCollectStopped(survey.getId(), buildSchema()));

        // mock 数据：改为提示停收
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quota.getId())
                .setFullStrategy(SurveyQuotaFullStrategyEnum.STOP_COLLECT.getStrategy()));

        // 调用，并断言
        assertTrue(optionQuotaService.isCollectStopped(survey.getId(), buildSchema()));
    }

    @Test
    public void testCreateQuotaList_cross() {
        mockCrossSchema();
        // mock 数据：北京 + 女 2 份，其中 1 份同时选了多个兴趣；上海 + 女 1 份
        createAnswer("q_city", choice("bj"), "q_sex", choice("f"));
        createAnswer("q_city", choice("bj"), "q_sex", choice("f"), "q_hobby", choice("run", "read"));
        createAnswer("q_city", choice("sh"), "q_sex", choice("f"));
        // 准备参数：题目顺序写反，以及同一题对的另一个组合
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Arrays.asList(buildCrossItem("q_sex|q_city", "f|bj"), buildCrossItem("q_city|q_hobby", "bj|run")));

        // 调用
        optionQuotaService.createQuotaList(reqVO, OWNER_ID);
        // 断言：按题目顺序保存，并按已有答卷初始化占用数
        Map<String, SurveyOptionQuotaDO> quotaMap = convertMap(optionQuotaMapper.selectList(), SurveyOptionQuotaDO::getItemKey);
        assertEquals(2, quotaMap.size());
        assertEquals("q_city|q_sex", quotaMap.get("bj|f").getQuestionKey());
        assertEquals(SurveyOptionQuotaTypeEnum.CROSS.getType(), quotaMap.get("bj|f").getType());
        assertEquals(2, quotaMap.get("bj|f").getUsedCount());
        assertEquals(1, quotaMap.get("bj|run").getUsedCount());

        // 调用，并断言：按任一题目都能查询到
        assertEquals(2, optionQuotaService.getQuotaList(survey.getId(), "q_city", OWNER_ID).size());
        List<SurveyOptionQuotaRespVO> quotas = optionQuotaService.getQuotaList(survey.getId(), "q_sex", OWNER_ID);
        assertEquals(1, quotas.size());
        assertFalse(quotas.get(0).getRemoved());

        // 调用，并断言异常：相同的组合，两种写法都不能重复
        for (SurveyOptionQuotaCreateListReqVO.Item item : Arrays.asList(
                buildCrossItem("q_city|q_sex", "bj|f"), buildCrossItem("q_sex|q_city", "f|bj"))) {
            assertServiceException(() -> optionQuotaService.createQuotaList(reqVO.setItems(
                    Collections.singletonList(item)), OWNER_ID), QUOTA_EXISTS);
        }
    }

    @Test
    public void testCreateQuotaList_crossInvalid() {
        mockCrossSchema();

        // 调用，并断言异常：同一道题、题目不存在、题型不支持、选项不存在、格式不正确
        for (SurveyOptionQuotaCreateListReqVO.Item item : Arrays.asList(
                buildCrossItem("q_city|q_city", "bj|sh"), buildCrossItem("q_city|q_none", "bj|f"),
                buildCrossItem("q_city|q_name", "bj|f"), buildCrossItem("q_city|q_sex", "bj|x"),
                buildCrossItem("q_city|q_sex", "bj"), buildCrossItem("q_city|q_sex|q_hobby", "bj|f|run"))) {
            assertServiceException(() -> optionQuotaService.createQuotaList(new SurveyOptionQuotaCreateListReqVO()
                            .setSurveyId(survey.getId()).setItems(Collections.singletonList(item)), OWNER_ID),
                    QUOTA_CROSS_QUESTION_INVALID);
        }
        // 断言：没有写入
        assertEquals(0, optionQuotaMapper.selectCount());

        // mock 数据：两道题目的标识过长
        SurveySchema schema = buildCrossSchema();
        schema.getQuestions().get(0).setKey("q_city_012345678901234567890");
        survey.setContent(schema);

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createQuotaList(new SurveyOptionQuotaCreateListReqVO()
                .setSurveyId(survey.getId()).setItems(Collections.singletonList(
                        buildCrossItem("q_city_012345678901234567890|q_sex", "bj|f"))), OWNER_ID), QUOTA_CROSS_KEY_TOO_LONG, 31);
    }

    @Test
    public void testUpdateQuotaUsedCount_cross() {
        // mock 数据：北京 + 女剩余 1 个，上海 + 女剩余 1 个
        SurveySchema schema = buildCrossSchema();
        SurveyOptionQuotaDO quotaBj = buildQuota(survey.getId(), SurveySlotKeyUtils.cross("q_city", "q_sex", "bj", "f"), 1, 0);
        SurveyOptionQuotaDO quotaSh = buildQuota(survey.getId(), SurveySlotKeyUtils.cross("q_city", "q_sex", "sh", "f"), 1, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaBj, quotaSh));
        Map<String, Object> answersBj = map("q_city", choice("bj"), "q_sex", choice("f"));
        Map<String, Object> answersSh = map("q_city", choice("sh"), "q_sex", choice("f"));
        List<SurveySlot> slotsBj = SurveySlotKeyUtils.build(schema, answersBj);
        List<SurveySlot> slotsSh = SurveySlotKeyUtils.build(schema, answersSh);

        // 调用：提交
        optionQuotaService.updateQuotaUsedCount(survey.getId(), schema, answersBj, Collections.emptyList(), slotsBj);
        // 断言
        assertEquals(1, optionQuotaMapper.selectById(quotaBj.getId()).getUsedCount());
        assertEquals(0, optionQuotaMapper.selectById(quotaSh.getId()).getUsedCount());

        // 调用，并断言异常：组合已满
        assertServiceException(() -> optionQuotaService.updateQuotaUsedCount(survey.getId(), schema, answersBj,
                Collections.emptyList(), slotsBj), QUOTA_CROSS_FULL, 1, "北京", 2, "女");

        // 调用：只修改城市，性别没有变化
        optionQuotaService.updateQuotaUsedCount(survey.getId(), schema, answersSh, slotsBj, slotsSh);
        // 断言：释放原组合，占用新组合
        assertEquals(0, optionQuotaMapper.selectById(quotaBj.getId()).getUsedCount());
        assertEquals(1, optionQuotaMapper.selectById(quotaSh.getId()).getUsedCount());

        // 调用：作废
        optionQuotaService.updateQuotaUsedCount(survey.getId(), schema, answersSh, slotsSh, Collections.emptyList());
        // 断言
        assertEquals(0, optionQuotaMapper.selectById(quotaSh.getId()).getUsedCount());
    }

    @Test
    public void testUpdateQuotaUsedCount_crossConcurrently() throws Exception {
        // mock 数据
        SurveySchema schema = buildCrossSchema();
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.cross("q_city", "q_sex", "bj", "f"), 5, 0);
        optionQuotaMapper.insert(quota);
        Map<String, Object> answers = map("q_city", choice("bj"), "q_sex", choice("f"));

        // 调用
        List<Throwable> errors = runConcurrently(12, index -> optionQuotaService.updateQuotaUsedCount(survey.getId(),
                schema, answers, Collections.emptyList(), SurveySlotKeyUtils.build(schema, answers)));
        // 断言：不超发
        assertEquals(7, errors.size());
        errors.forEach(error -> assertEquals(QUOTA_CROSS_FULL.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        assertEquals(5, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testReconcileQuotaList_cross() {
        mockCrossSchema();
        // mock 数据：实际 1 份，占用数记为 4
        createAnswer("q_city", choice("bj"), "q_sex", choice("f"));
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.cross("q_city", "q_sex", "bj", "f"), 5, 4);
        optionQuotaMapper.insert(quota);

        // 调用
        assertEquals(1, optionQuotaService.reconcileQuotaList(survey.getId(), OWNER_ID).size());
        // 断言
        assertEquals(1, optionQuotaMapper.selectById(quota.getId()).getUsedCount());
    }

    @Test
    public void testGetPublicQuotaList_cross() {
        // mock 数据：已满的组合，以及选项已删除的组合
        optionQuotaMapper.insertBatch(Arrays.asList(
                buildQuota(survey.getId(), SurveySlotKeyUtils.cross("q_city", "q_sex", "bj", "f"), 2, 2),
                buildQuota(survey.getId(), SurveySlotKeyUtils.cross("q_city", "q_sex", "removed", "f"), 2, 0)));
        SurveySchema schema = buildCrossSchema();

        // 调用
        List<SurveyQuotaRespVO> quotas = optionQuotaService.getPublicQuotaList(survey.getId(), schema);
        // 断言：只有两道题都开启时才展示余量
        assertEquals(1, quotas.size());
        assertEquals("q_city|q_sex", quotas.get(0).getQuestionKey());
        assertEquals("bj|f", quotas.get(0).getItemKey());
        assertEquals(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy(), quotas.get(0).getFullStrategy());
        assertTrue(quotas.get(0).getFull());
        assertNull(quotas.get(0).getRemain());
        schema.getQuestions().get(0).setProps(map("showRemain", true));
        assertNull(optionQuotaService.getPublicQuotaList(survey.getId(), schema).get(0).getRemain());
        schema.getQuestions().get(1).setProps(map("showRemain", true));
        assertEquals(0, optionQuotaService.getPublicQuotaList(survey.getId(), schema).get(0).getRemain());

        // 调用，并断言：预览时返回全部名额
        SurveyQuotaRespVO previewQuota = optionQuotaService.getPreviewQuotaList(survey.getId(), schema).get(0);
        assertEquals(2, previewQuota.getRemain());
    }

    private void mockCrossSchema() {
        survey.setContent(buildCrossSchema());
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildCrossSchema());
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey).setContent(buildCrossSchema()));
    }

    private static SurveySchema buildCrossSchema() {
        return new SurveySchema().setQuestions(Arrays.asList(
                question("q_city", "radio", "城市").setOptions(Arrays.asList(option("bj", "北京"), option("sh", "上海"))),
                question("q_sex", "select_radio", "性别").setOptions(Arrays.asList(option("m", "男"), option("f", "女"))),
                question("q_hobby", "checkbox", "兴趣").setOptions(Arrays.asList(option("run", "跑步"), option("read", "阅读"))),
                question("q_name", "input_text", "姓名")));
    }

    private static SurveyOptionQuotaCreateListReqVO.Item buildCrossItem(String questionKey, String itemKey) {
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey(questionKey).setItemKey(itemKey).setLimitCount(5)
                .setFullStrategy(SurveyQuotaFullStrategyEnum.DISABLE_OPTION.getStrategy());
        return item;
    }

    /**
     * 新增从未发布的草稿，并作为当前问卷
     */
    private void createDraftSurvey() {
        survey = buildSurvey(new SurveyDO.Collect()).setStatus(SurveyStatusEnum.DRAFT.getStatus())
                .setVersion(null);
        surveyMapper.insert(survey);
        when(permissionService.validateSurveyReadable(any(), any())).thenReturn(survey);
        when(permissionService.validateSurveyWritable(any(), any())).thenReturn(survey);
    }

    /**
     * 断言修改、删除都抛出指定异常，且名额没有变化
     */
    private void assertUpdateAndDeleteFail(SurveyOptionQuotaDO quota, Integer limitCount, ErrorCode errorCode) {
        assertServiceException(() -> optionQuotaService.updateQuotaList(
                buildUpdateListReqVO(limitCount, quota.getId()), OWNER_ID), errorCode);
        assertServiceException(() -> optionQuotaService.deleteQuotaList(survey.getId(),
                Collections.singletonList(quota.getId()), OWNER_ID), errorCode);
        SurveyOptionQuotaDO dbQuota = optionQuotaMapper.selectById(quota.getId());
        assertEquals(quota.getLimitCount(), dbQuota.getLimitCount());
        assertEquals(quota.getUsedCount(), dbQuota.getUsedCount());
    }

    private SurveyOptionQuotaUpdateListReqVO buildUpdateListReqVO(Integer limitCount, Long... ids) {
        return new SurveyOptionQuotaUpdateListReqVO().setSurveyId(survey.getId())
                .setIds(Arrays.asList(ids)).setLimitCount(limitCount);
    }

    private SurveyOptionQuotaCreateBookingListReqVO buildBookingReqVO(LocalDate startDate, LocalDate endDate,
                                                                      LocalTime endTime, Integer intervalMinutes) {
        return new SurveyOptionQuotaCreateBookingListReqVO().setSurveyId(survey.getId())
                .setQuestionKey("q_booking").setStartDate(startDate).setEndDate(endDate)
                .setWeekdays(SetUtils.asSet(1, 2, 3, 4, 5, 6, 7)).setStartTime(LocalTime.of(9, 0))
                .setEndTime(endTime).setIntervalMinutes(intervalMinutes).setLimitCount(2);
    }

    private void createAnswer(Object... answers) {
        answerMapper.insert(buildAnswer(survey.getId(), answers));
    }

    private static SurveySlot buildBookingSlot(LocalDate date, String slot) {
        return SurveySlotKeyUtils.booking("q_booking", PURE_DATE_FORMATTER.format(date), slot);
    }

}
