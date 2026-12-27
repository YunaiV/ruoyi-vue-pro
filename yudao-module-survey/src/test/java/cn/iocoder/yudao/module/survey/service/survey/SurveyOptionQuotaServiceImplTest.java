package cn.iocoder.yudao.module.survey.service.survey;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.open.vo.SurveyPublicQuotaRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.*;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyPermissionLevelEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyAccessRespBO;
import jakarta.annotation.Resource;
import org.apache.ibatis.exceptions.PersistenceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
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
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OTHER_TENANT_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.OWNER_ID;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyOptionQuotaServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SurveyOptionQuotaServiceImpl.class, SurveyTestData.TenantConfiguration.class})
public class SurveyOptionQuotaServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SurveyOptionQuotaServiceImpl optionQuotaService;

    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private PlatformTransactionManager transactionManager;
    @Resource
    private SurveyAnswerMapper answerMapper;

    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyVersionService versionService;

    private SurveyDO survey;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        setLoginUser(OWNER_ID);
        survey = buildSurvey(new SurveyDO.Collect()).setStatus(SurveyStatusEnum.PAUSED.getStatus());
        surveyMapper.insert(survey);
        when(permissionService.validatePermission(any(), any(), any())).thenReturn(survey);
        when(permissionService.validateVisible(any(), any())).thenReturn(survey);
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanEdit(true)
                .setCanViewData(true).setDataEgress(true));
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey));
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema());
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testGetQuotaList_dataPermission() {
        // mock 数据
        optionQuotaMapper.insert(buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3));

        // 调用：有数据权限
        List<SurveyOptionQuotaRespVO> quotas = optionQuotaService.getQuotaList(OWNER_ID, survey.getId(), null);
        // 断言
        assertEquals(1, quotas.size());
        assertEquals(3, quotas.get(0).getUsedCount());

        // mock 方法：仅可编辑
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanEdit(true));

        // 调用：没有数据权限
        quotas = optionQuotaService.getQuotaList(OWNER_ID, survey.getId(), null);
        // 断言：不返回已占用数，其余字段照常返回
        assertEquals(1, quotas.size());
        assertNull(quotas.get(0).getUsedCount());
        assertEquals(5, quotas.get(0).getLimitCount());
        assertEquals(SurveyOptionQuotaTypeEnum.OPTION.getType(), quotas.get(0).getType());
        assertEquals("a", quotas.get(0).getItemKey());
        assertFalse(quotas.get(0).getRemoved());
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
        optionQuotaService.createQuotaList(OWNER_ID, reqVO);
        // 断言：已占用数按已有答卷初始化
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectList();
        assertEquals(1, quotas.size());
        assertEquals("q_radio", quotas.get(0).getQuestionKey());
        assertEquals(SurveyOptionQuotaTypeEnum.OPTION.getType(), quotas.get(0).getType());
        assertEquals("a", quotas.get(0).getItemKey());
        assertEquals(2, quotas.get(0).getUsedCount());

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createQuotaList(OWNER_ID, reqVO), QUOTA_EXISTS);
        item.setItemKey("x");
        assertServiceException(() -> optionQuotaService.createQuotaList(OWNER_ID, reqVO), QUOTA_QUESTION_INVALID);
    }

    @Test
    public void testCreateQuotaList_noDataPermission() {
        // mock 数据：发布过的问卷，已有 2 份选了甲
        createAnswer("q_radio", choice("a"));
        createAnswer("q_radio", choice("a"));
        // 准备参数：上限小于已有答卷数
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item));
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用
        optionQuotaService.createQuotaList(OWNER_ID, reqVO);
        // 断言：仍可新增，已占用数按已有答卷初始化
        List<SurveyOptionQuotaDO> quotas = optionQuotaMapper.selectList();
        assertEquals(1, quotas.size());
        assertEquals(2, quotas.get(0).getUsedCount());
        // 断言：列表不返回已占用数
        assertNull(optionQuotaService.getQuotaList(OWNER_ID, survey.getId(), null).get(0).getUsedCount());
    }

    @Test
    public void testCreateQuotaList_surveyDeleted() {
        // mock 数据：问卷已被删除
        surveyMapper.deleteById(survey.getId());
        // 准备参数
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item));

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createQuotaList(OWNER_ID, reqVO), SURVEY_NOT_EXISTS);
        // 断言：名额没有写入
        assertEquals(0, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateQuotaList_duplicateKey() {
        // mock 数据：唯一键不含租户，用其它租户的记录模拟查询之后才写入的冲突
        TenantUtils.execute(OTHER_TENANT_ID, () -> optionQuotaMapper.insert(
                buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 5, 0)));
        // 准备参数
        SurveyOptionQuotaCreateListReqVO.Item itemA = new SurveyOptionQuotaCreateListReqVO.Item();
        itemA.setQuestionKey("q_radio").setItemKey("a").setLimitCount(1).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO.Item itemB = new SurveyOptionQuotaCreateListReqVO.Item();
        itemB.setQuestionKey("q_radio").setItemKey("b").setLimitCount(1).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Arrays.asList(itemA, itemB));

        // 调用，并断言异常
        assertThrows(PersistenceException.class, () -> optionQuotaService.createQuotaList(OWNER_ID, reqVO));
        // 断言：不冲突的选项也没有写入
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
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(OWNER_ID, reqVO);
        // 断言
        assertEquals(6, respVO.getCreated());

        // 调用：重复生成时跳过
        respVO = optionQuotaService.createBookingQuotaList(OWNER_ID, reqVO);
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
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(OWNER_ID, reqVO);
        // 断言
        assertEquals(672, respVO.getCreated());
        assertEquals(0, respVO.getUpdated());
        assertEquals(0, respVO.getSkipped());
        assertEquals(672, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList_requestExceeded() {
        // 准备参数：7 天，每天 143 段，共 1001 个
        LocalDate today = LocalDate.now();
        SurveyOptionQuotaCreateBookingListReqVO reqVO = buildBookingReqVO(today.plusDays(1), today.plusDays(7),
                LocalTime.of(20, 55), 5);

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createBookingQuotaList(OWNER_ID, reqVO),
                QUOTA_BOOKING_REQUEST_EXCEEDED, 1000);
        // 断言：没有写入
        assertEquals(0, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList_questionExceeded() {
        // 准备参数
        LocalDate today = LocalDate.now();

        // 调用：分两次生成，每次 10 天，每天 100 段
        SurveyOptionQuotaCreateBookingListRespVO firstRespVO = optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(today.plusDays(1), today.plusDays(10), LocalTime.of(17, 20), 5));
        SurveyOptionQuotaCreateBookingListRespVO secondRespVO = optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(today.plusDays(11), today.plusDays(20), LocalTime.of(17, 20), 5));
        // 断言：正好达到单次与单题上限
        assertEquals(1000, firstRespVO.getCreated());
        assertEquals(1000, secondRespVO.getCreated());

        // 调用，并断言异常：再生成 1 个
        assertServiceException(() -> optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(today.plusDays(21), today.plusDays(21), LocalTime.of(9, 5), 5)),
                QUOTA_BOOKING_SLOT_EXCEEDED, 2000);
        // 断言：没有多写入
        assertEquals(2000, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList_concurrently() throws Exception {
        // mock 数据：已有 1900 个时段，分两次生成，每次 10 天，每天 95 段
        LocalDate today = LocalDate.now();
        optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(today.plusDays(1), today.plusDays(10), LocalTime.of(16, 55), 5));
        optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(today.plusDays(11), today.plusDays(20), LocalTime.of(16, 55), 5));
        assertEquals(1900, optionQuotaMapper.selectCount());

        // 调用：两个请求各生成 100 个，日期不重叠
        List<Throwable> errors = runConcurrently(2, index -> {
            setLoginUser(OWNER_ID);
            try {
                LocalDate day = today.plusDays(21 + index);
                optionQuotaService.createBookingQuotaList(OWNER_ID,
                        buildBookingReqVO(day, day, LocalTime.of(17, 20), 5));
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
        // 断言：只有一个成功；另一个等待前者提交后，因总数超限被拒绝
        assertEquals(1, errors.size(), errors::toString);
        assertEquals(QUOTA_BOOKING_SLOT_EXCEEDED.getCode(),
                assertInstanceOf(ServiceException.class, errors.get(0)).getCode());
        // 断言：没有超过单题上限
        assertEquals(2000, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingQuotaList_surveyDeleted() {
        // mock 数据：问卷已被删除
        surveyMapper.deleteById(survey.getId());
        // 准备参数
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        SurveyOptionQuotaCreateBookingListReqVO reqVO = buildBookingReqVO(tomorrow, tomorrow, LocalTime.of(12, 0), 60);

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.createBookingQuotaList(OWNER_ID, reqVO), SURVEY_NOT_EXISTS);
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
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(OWNER_ID, reqVO);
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
    public void testCreateBookingQuotaList_noDataPermission() {
        // mock 数据：发布过的问卷，明天有 1 个已占用的时段、1 个空闲的时段
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        SurveyOptionQuotaDO usedQuota = buildQuota(survey.getId(), buildBookingSlot(tomorrow, "0900-1000"), 5, 3);
        SurveyOptionQuotaDO freeQuota = buildQuota(survey.getId(), buildBookingSlot(tomorrow, "1000-1100"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(usedQuota, freeQuota));
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用：不更新已存在的时段
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(tomorrow, tomorrow, LocalTime.of(12, 0), 60));
        // 断言：只新增，已存在的时段无论是否占用都跳过
        assertEquals(1, respVO.getCreated());
        assertEquals(0, respVO.getUpdated());
        assertEquals(2, respVO.getSkipped());

        // 调用，并断言异常：更新已存在的时段，无论时段是否存在
        assertServiceException(() -> optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(tomorrow, tomorrow, LocalTime.of(12, 0), 60).setUpdateExisting(true)),
                SURVEY_NO_PERMISSION);
        assertServiceException(() -> optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(tomorrow.plusDays(1), tomorrow.plusDays(1), LocalTime.of(12, 0), 60)
                        .setUpdateExisting(true)), SURVEY_NO_PERMISSION);
        // 断言：没有新增，也没有更新
        assertEquals(3, optionQuotaMapper.selectCount());
        assertEquals(5, optionQuotaMapper.selectById(usedQuota.getId()).getLimitCount());
        assertEquals(5, optionQuotaMapper.selectById(freeQuota.getId()).getLimitCount());
    }

    @Test
    public void testCreateBookingQuotaList_draftNoDataPermission() {
        // mock 数据：从未发布的草稿，明天有 1 个已存在的时段
        createDraftSurvey();
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(),
                buildBookingSlot(tomorrow, "0900-1000"), 5, 0);
        optionQuotaMapper.insert(quota);
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(OWNER_ID,
                buildBookingReqVO(tomorrow, tomorrow, LocalTime.of(12, 0), 60).setUpdateExisting(true));
        // 断言
        assertEquals(2, respVO.getCreated());
        assertEquals(1, respVO.getUpdated());
        assertEquals(0, respVO.getSkipped());
        assertEquals(2, optionQuotaMapper.selectById(quota.getId()).getLimitCount());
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
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用
        optionQuotaService.createQuotaList(OWNER_ID, reqVO);
        SurveyOptionQuotaCreateBookingListRespVO respVO = optionQuotaService.createBookingQuotaList(OWNER_ID,
                bookingReqVO);
        // 断言
        assertEquals(3, respVO.getCreated());
        assertEquals(4, optionQuotaMapper.selectCount());
    }

    @Test
    public void testCreateBookingAndUpdateQuota_draftConcurrently() throws Exception {
        // mock 数据：从未发布的草稿，明天有 3 个已存在的时段
        createDraftSurvey();
        LocalDate tomorrow = LocalDate.now().plusDays(1);
        SurveyOptionQuotaDO quotaA = buildQuota(survey.getId(), buildBookingSlot(tomorrow, "0900-1000"), 5, 0);
        SurveyOptionQuotaDO quotaB = buildQuota(survey.getId(), buildBookingSlot(tomorrow, "1000-1100"), 5, 0);
        SurveyOptionQuotaDO quotaC = buildQuota(survey.getId(), buildBookingSlot(tomorrow, "1100-1200"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB, quotaC));
        // 准备参数：生成 8 个时段，含已存在的 3 个
        SurveyOptionQuotaCreateBookingListReqVO bookingReqVO = buildBookingReqVO(tomorrow, tomorrow,
                LocalTime.of(17, 0), 60).setUpdateExisting(true);
        SurveyOptionQuotaUpdateLimitListReqVO updateReqVO = buildUpdateLimitListReqVO(quotaA.getId(), 6);
        updateReqVO.setIds(Arrays.asList(quotaA.getId(), quotaB.getId(), quotaC.getId()));
        // mock 方法：另一用户仅可编辑
        Long editorId = OWNER_ID + 1;
        when(permissionService.getAccess(any(), eq(editorId))).thenReturn(new SurveyAccessRespBO().setCanEdit(true));

        // 调用：双权用户生成预约并更新已有时段，同时仅可编辑的用户批量修改
        List<Throwable> errors = runConcurrently(8, index -> {
            setLoginUser(OWNER_ID);
            try {
                if (index % 2 == 0) {
                    optionQuotaService.createBookingQuotaList(OWNER_ID, bookingReqVO);
                } else {
                    optionQuotaService.updateQuotaLimitList(editorId, updateReqVO);
                }
            } finally {
                SecurityContextHolder.clearContext();
            }
        });
        // 断言：没有死锁，时段没有重复
        assertTrue(errors.isEmpty(), errors::toString);
        assertEquals(8, optionQuotaMapper.selectCount());
        // 断言：批量修改没有交错，3 个时段的上限一致
        Integer limitCount = optionQuotaMapper.selectById(quotaA.getId()).getLimitCount();
        assertTrue(limitCount == 2 || limitCount == 6);
        assertEquals(limitCount, optionQuotaMapper.selectById(quotaB.getId()).getLimitCount());
        assertEquals(limitCount, optionQuotaMapper.selectById(quotaC.getId()).getLimitCount());
    }

    @Test
    public void testUpdateAndDeleteQuota_used() {
        // mock 数据
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3);
        optionQuotaMapper.insert(quota);
        SurveyOptionQuotaUpdateReqVO reqVO = new SurveyOptionQuotaUpdateReqVO().setId(quota.getId())
                .setLimitCount(2).setFullStrategy(1);

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.updateQuota(OWNER_ID, reqVO), QUOTA_LIMIT_LESS_THAN_USED, 3);
        assertServiceException(() -> optionQuotaService.deleteQuotaList(OWNER_ID, survey.getId(),
                Collections.singletonList(quota.getId())), QUOTA_USED_CANNOT_DELETE);

        // 调用
        optionQuotaService.updateQuota(OWNER_ID, reqVO.setLimitCount(3));
        // 断言
        assertEquals(3, optionQuotaMapper.selectById(quota.getId()).getLimitCount());
    }

    @Test
    public void testUpdateAndDeleteQuota_noDataPermission() {
        // mock 数据：发布过的问卷，甲已占用、乙空闲
        SurveyOptionQuotaDO usedQuota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3);
        SurveyOptionQuotaDO freeQuota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(usedQuota, freeQuota));
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用，并断言异常：无论是否占用、调高还是调低，结果都一致
        for (SurveyOptionQuotaDO quota : Arrays.asList(usedQuota, freeQuota)) {
            assertUpdateAndDeleteFail(quota, 2, SURVEY_NO_PERMISSION);
            assertUpdateAndDeleteFail(quota, 10, SURVEY_NO_PERMISSION);
        }
    }

    @Test
    public void testUpdateAndDeleteQuota_publishedNoDataPermission() {
        // mock 数据
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 0);
        optionQuotaMapper.insert(quota);
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用，并断言异常：只有发布版本
        survey.setStatus(SurveyStatusEnum.DRAFT.getStatus()).setVersion(1);
        assertUpdateAndDeleteFail(quota, 10, SURVEY_NO_PERMISSION);

        // 调用，并断言异常：只有状态
        survey.setVersion(null).setStatus(SurveyStatusEnum.PAUSED.getStatus());
        assertUpdateAndDeleteFail(quota, 10, SURVEY_NO_PERMISSION);
        survey.setStatus(SurveyStatusEnum.COLLECTING.getStatus());
        assertUpdateAndDeleteFail(quota, 10, SURVEY_NO_PERMISSION);
    }

    @Test
    public void testUpdateAndDeleteQuota_draftNoDataPermission() {
        // mock 数据：从未发布的草稿
        createDraftSurvey();
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 0);
        optionQuotaMapper.insert(quota);
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用：单个修改
        optionQuotaService.updateQuota(OWNER_ID, new SurveyOptionQuotaUpdateReqVO().setId(quota.getId())
                .setLimitCount(2).setFullStrategy(1));
        // 断言
        assertEquals(2, optionQuotaMapper.selectById(quota.getId()).getLimitCount());

        // 调用：批量修改
        SurveyOptionQuotaUpdateLimitListRespVO respVO = optionQuotaService.updateQuotaLimitList(OWNER_ID,
                buildUpdateLimitListReqVO(quota.getId(), 8));
        // 断言
        assertEquals(1, respVO.getUpdated());
        assertTrue(respVO.getConflicts().isEmpty());
        assertEquals(8, optionQuotaMapper.selectById(quota.getId()).getLimitCount());

        // 调用：删除
        optionQuotaService.deleteQuotaList(OWNER_ID, survey.getId(), Collections.singletonList(quota.getId()));
        // 断言
        assertEquals(0, optionQuotaMapper.selectCount());
    }

    @Test
    public void testUpdateAndDeleteQuota_draftUsedNoDataPermission() {
        // mock 数据：从未发布的草稿没有答卷，模拟异常残留的占用数
        createDraftSurvey();
        SurveyOptionQuotaDO quota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3);
        optionQuotaMapper.insert(quota);
        // 准备参数
        SurveyOptionQuotaUpdateReqVO updateReqVO = new SurveyOptionQuotaUpdateReqVO().setId(quota.getId())
                .setLimitCount(2).setFullStrategy(1);
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用，并断言异常：提示不带已占用数，已占用的仍不能删除
        assertServiceException(() -> optionQuotaService.updateQuota(OWNER_ID, updateReqVO), QUOTA_LIMIT_TOO_SMALL);
        assertServiceException(() -> optionQuotaService.deleteQuotaList(OWNER_ID, survey.getId(),
                Collections.singletonList(quota.getId())), QUOTA_USED_CANNOT_DELETE);

        // 调用：批量修改
        SurveyOptionQuotaUpdateLimitListRespVO respVO = optionQuotaService.updateQuotaLimitList(OWNER_ID,
                buildUpdateLimitListReqVO(quota.getId(), 2));
        // 断言：冲突的名额不带已占用数
        assertEquals(0, respVO.getUpdated());
        assertEquals(1, respVO.getConflicts().size());
        assertEquals("q_radio", respVO.getConflicts().get(0).getQuestionKey());
        assertEquals("a", respVO.getConflicts().get(0).getItemKey());
        assertNull(respVO.getConflicts().get(0).getUsedCount());

        // 调用：上限不小于已占用数
        optionQuotaService.updateQuota(OWNER_ID, updateReqVO.setLimitCount(3));
        // 断言
        assertEquals(3, optionQuotaMapper.selectById(quota.getId()).getLimitCount());
    }

    @Test
    public void testUpdateQuotaLimitList_conflict() {
        // mock 数据：发布过的问卷，甲已占用、乙空闲
        SurveyOptionQuotaDO usedQuota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 3);
        SurveyOptionQuotaDO freeQuota = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(usedQuota, freeQuota));

        // 调用：同时具备编辑与数据权限
        SurveyOptionQuotaUpdateLimitListRespVO usedRespVO = optionQuotaService.updateQuotaLimitList(OWNER_ID,
                buildUpdateLimitListReqVO(usedQuota.getId(), 2));
        SurveyOptionQuotaUpdateLimitListRespVO freeRespVO = optionQuotaService.updateQuotaLimitList(OWNER_ID,
                buildUpdateLimitListReqVO(freeQuota.getId(), 2));
        // 断言：冲突的名额带已占用数
        assertEquals(0, usedRespVO.getUpdated());
        assertEquals(1, usedRespVO.getConflicts().size());
        assertEquals(3, usedRespVO.getConflicts().get(0).getUsedCount());
        assertEquals(5, optionQuotaMapper.selectById(usedQuota.getId()).getLimitCount());
        // 断言：没有冲突的正常更新
        assertEquals(1, freeRespVO.getUpdated());
        assertEquals(2, optionQuotaMapper.selectById(freeQuota.getId()).getLimitCount());
    }

    @Test
    public void testReconcileQuotaList_noDataPermission() {
        // mock 数据：没有答卷，甲的计数有偏差、乙没有偏差
        SurveyOptionQuotaDO quotaA = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "a"), 5, 4);
        SurveyOptionQuotaDO quotaB = buildQuota(survey.getId(), SurveySlotKeyUtils.option("q_radio", "b"), 5, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));
        // mock 方法：仅可编辑
        mockEditOnly();

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.reconcileQuotaList(OWNER_ID, survey.getId()),
                SURVEY_NO_PERMISSION);
        // 断言：没有校准
        assertEquals(4, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(0, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());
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
        List<SurveyOptionQuotaReconcileRespVO> changes = optionQuotaService.reconcileQuotaList(OWNER_ID, survey.getId());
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
        when(permissionService.validatePermission(any(), any(), any())).thenReturn(
                surveyMapper.selectById(survey.getId()));

        // 调用，并断言异常
        assertServiceException(() -> optionQuotaService.reconcileQuotaList(OWNER_ID, survey.getId()),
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
        List<SurveyPublicQuotaRespVO> quotas = optionQuotaService.getPublicQuotaList(survey.getId(), buildSchema());
        // 断言：选项默认不展示余量，预约默认展示；不返回已删除的选项
        assertEquals(2, quotas.size());
        Map<String, SurveyPublicQuotaRespVO> quotaMap = convertMap(quotas, SurveyPublicQuotaRespVO::getItemKey);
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

    /**
     * 模拟仅可编辑、没有数据权限的协作者
     */
    private void mockEditOnly() {
        when(permissionService.getAccess(any(), any())).thenReturn(new SurveyAccessRespBO().setCanEdit(true));
        when(permissionService.validatePermission(any(), any(), eq(SurveyPermissionLevelEnum.ADMIN)))
                .thenThrow(exception(SURVEY_NO_PERMISSION));
    }

    /**
     * 新增从未发布的草稿，并作为当前问卷；须先于 {@link #mockEditOnly()} 调用
     */
    private void createDraftSurvey() {
        survey = buildSurvey(new SurveyDO.Collect()).setStatus(SurveyStatusEnum.DRAFT.getStatus())
                .setVersion(null);
        surveyMapper.insert(survey);
        when(permissionService.validatePermission(any(), any(), any())).thenReturn(survey);
    }

    /**
     * 断言单个修改、批量修改、删除都抛出指定异常，且名额没有变化
     */
    private void assertUpdateAndDeleteFail(SurveyOptionQuotaDO quota, Integer limitCount, ErrorCode errorCode) {
        assertServiceException(() -> optionQuotaService.updateQuota(OWNER_ID, new SurveyOptionQuotaUpdateReqVO()
                .setId(quota.getId()).setLimitCount(limitCount).setFullStrategy(1)), errorCode);
        assertServiceException(() -> optionQuotaService.updateQuotaLimitList(OWNER_ID,
                buildUpdateLimitListReqVO(quota.getId(), limitCount)), errorCode);
        assertServiceException(() -> optionQuotaService.deleteQuotaList(OWNER_ID, survey.getId(),
                Collections.singletonList(quota.getId())), errorCode);
        SurveyOptionQuotaDO dbQuota = optionQuotaMapper.selectById(quota.getId());
        assertEquals(quota.getLimitCount(), dbQuota.getLimitCount());
        assertEquals(quota.getUsedCount(), dbQuota.getUsedCount());
    }

    private SurveyOptionQuotaUpdateLimitListReqVO buildUpdateLimitListReqVO(Long id, Integer limitCount) {
        return JsonUtils.parseObject(String.format("{\"surveyId\":%d,\"ids\":[%d],\"limitCount\":%d}",
                survey.getId(), id, limitCount), SurveyOptionQuotaUpdateLimitListReqVO.class);
    }

    private SurveyOptionQuotaCreateBookingListReqVO buildBookingReqVO(LocalDate startDate, LocalDate endDate,
                                                                      LocalTime endTime, Integer intervalMinutes) {
        return new SurveyOptionQuotaCreateBookingListReqVO().setSurveyId(survey.getId())
                .setQuestionKey("q_booking").setStartDate(startDate).setEndDate(endDate)
                .setWeekdays(SetUtils.asSet(1, 2, 3, 4, 5, 6, 7)).setStartTime(LocalTime.of(9, 0))
                .setEndTime(endTime).setIntervalMinutes(intervalMinutes).setLimitCount(2);
    }

    private void createAnswer(String questionKey, Map<String, Object> value) {
        answerMapper.insert(buildAnswer(survey.getId(), questionKey, value));
    }

    private static SurveySlot buildBookingSlot(LocalDate date, String slot) {
        return SurveySlotKeyUtils.booking("q_booking", PURE_DATE_FORMATTER.format(date), slot);
    }

}
