package cn.iocoder.yudao.module.survey.service.answer;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.quota.SurveyOptionQuotaCreateListReqVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyOptionQuotaDO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyTargetDO;
import cn.iocoder.yudao.module.survey.dal.mysql.answer.SurveyAnswerMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyOptionQuotaMapper;
import cn.iocoder.yudao.module.survey.dal.mysql.survey.SurveyTargetMapper;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyStatusEnum;
import cn.iocoder.yudao.module.survey.enums.webhook.SurveyWebhookEventEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlot;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySlotKeyUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyAnswerSubmitBO;
import cn.iocoder.yudao.module.survey.service.survey.SurveyOptionQuotaServiceImpl;
import cn.iocoder.yudao.module.survey.service.survey.SurveyPermissionService;
import cn.iocoder.yudao.module.survey.service.survey.SurveyTestData;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.service.webhook.SurveyWebhookLogService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;
import static cn.iocoder.yudao.module.survey.service.answer.SurveySubmitTestData.*;
import static cn.iocoder.yudao.module.survey.service.survey.SurveyTestData.TENANT_ID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link SurveyAnswerTxServiceImpl} 的单元测试类，覆盖作废、恢复、删除、自助修改与总量更新失败的原因
 *
 * @author 芋道源码
 */
@Import({SurveyAnswerTxServiceImpl.class, SurveyOptionQuotaServiceImpl.class,
        SurveyTestData.TenantConfiguration.class})
public class SurveyAnswerTxServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 100L;
    private static final SurveySlot SLOT_A = SurveySlotKeyUtils.option("q_radio", "a");
    private static final SurveySlot SLOT_B = SurveySlotKeyUtils.option("q_radio", "b");

    @Resource
    private SurveyAnswerTxServiceImpl answerTxService;
    @Resource
    private SurveyOptionQuotaServiceImpl optionQuotaService;

    @Resource
    private SurveyMapper surveyMapper;
    @Resource
    private SurveyAnswerMapper answerMapper;
    @Resource
    private SurveyOptionQuotaMapper optionQuotaMapper;
    @Resource
    private SurveyTargetMapper targetMapper;

    @MockitoBean
    private SurveyVersionService versionService;
    @MockitoBean
    private SurveyPermissionService permissionService;
    @MockitoBean
    private SurveyWebhookLogService webhookLogService;
    private SurveyDO survey;
    private SurveyOptionQuotaDO quotaA;
    private SurveyOptionQuotaDO quotaB;
    private SurveyTargetDO target;
    private SurveyAnswerDO answer;

    /**
     * 每个用例都从「已有 1 份选了甲的有效答卷」开始
     */
    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        when(versionService.getSchema(any(), any())).thenAnswer(invocation -> buildSchema());
        survey = buildSurvey(new SurveyDO.Collect()).setAnswerCount(1).setMaxAnswerCount(2).setPerTargetLimit(1);
        surveyMapper.insert(survey);
        when(versionService.getVersion(any(), any())).thenReturn(buildVersion(survey));
        quotaA = buildQuota(survey.getId(), SLOT_A, 1, 1);
        quotaB = buildQuota(survey.getId(), SLOT_B, 1, 0);
        optionQuotaMapper.insertBatch(Arrays.asList(quotaA, quotaB));
        target = createTarget(1);
        answer = buildAnswer(survey.getId(), "q_radio", choice("a")).setTargetId(target.getId());
        answerMapper.insert(answer);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testSubmitAnswer_targetUpdateTimeUnchanged() {
        // mock 数据：未提交过的填报对象
        LocalDateTime updateTime = LocalDateTime.of(2026, 1, 1, 0, 0);
        SurveyTargetDO updateObj = new SurveyTargetDO().setId(target.getId()).setSubmitCount(0);
        updateObj.setUpdateTime(updateTime);
        targetMapper.updateById(updateObj);
        // 准备参数
        SurveyAnswerSubmitBO submitBO = buildAnswerSubmitBO("b", SLOT_B);
        submitBO.getAnswer().setTargetId(target.getId());

        // 调用
        answerTxService.submitAnswer(submitBO);
        // 断言：次数与最后提交时间已登记，更新时间不变，不会暴露匿名问卷的提交时间
        SurveyTargetDO dbTarget = targetMapper.selectById(target.getId());
        assertEquals(1, dbTarget.getSubmitCount());
        assertNotNull(dbTarget.getLastSubmitTime());
        assertEquals(updateTime, dbTarget.getUpdateTime());
    }

    @Test
    public void testInvalidAndRestoreAnswer_success() {
        // 调用：作废
        assertTrue(answerTxService.invalidAnswer(answer.getId(), "重复"));
        // 断言
        SurveyAnswerDO dbAnswer = answerMapper.selectById(answer.getId());
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), dbAnswer.getStatus());
        assertEquals("重复", dbAnswer.getReviewRemark());
        assertUsed(0, 0, 0, 0);
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("invalid"));

        // 调用，并断言：重复作废不再扣减
        assertFalse(answerTxService.invalidAnswer(answer.getId(), "重复"));
        assertUsed(0, 0, 0, 0);

        // 调用：恢复
        assertTrue(answerTxService.restoreAnswer(answer.getId(), null));
        // 断言
        dbAnswer = answerMapper.selectById(answer.getId());
        assertEquals(SurveyAnswerStatusEnum.VALID.getStatus(), dbAnswer.getStatus());
        assertNull(dbAnswer.getReviewRemark());
        assertUsed(1, 0, 1, 1);
        verify(webhookLogService).createWebhookLogList(any(), any(),
                eq(SurveyWebhookEventEnum.ANSWER_STATUS_CHANGE), eq("restore"));
    }

    @Test
    public void testRestoreAnswer_full() {
        // mock 数据：作废后名额被他人占用
        answerTxService.invalidAnswer(answer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用，并断言异常：名额不足时整体回滚
        assertServiceException(() -> answerTxService.restoreAnswer(answer.getId(), null),
                QUOTA_FULL, "1", "甲");
        // 断言：占用与状态都没有变化
        assertUsed(1, 0, 0, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), answerMapper.selectById(answer.getId()).getStatus());

        // mock 数据：总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(0));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnswerCount(2));

        // 调用，并断言异常
        assertServiceException(() -> answerTxService.restoreAnswer(answer.getId(), null),
                ANSWER_RESTORE_TOTAL_FULL);
        // 断言：占用没有变化
        assertUsed(0, 0, 0, 2);

        // mock 数据：填报次数已用完
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnswerCount(0));
        targetMapper.updateById(new SurveyTargetDO().setId(target.getId()).setSubmitCount(1));

        // 调用，并断言异常
        assertServiceException(() -> answerTxService.restoreAnswer(answer.getId(), null),
                TARGET_RESTORE_LIMIT_EXCEEDED);
        // 断言：占用没有变化
        assertUsed(0, 0, 1, 0);
    }

    @Test
    public void testRestoreAnswer_targetReAdded() {
        // mock 数据：作废后移除员工，重新加入名单并再次提交
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId()).setUserId(USER_ID));
        answerTxService.invalidAnswer(answer.getId(), "重复");
        removeTarget();
        target = createTarget(1);

        // 调用，并断言异常：新对象已达到限次
        assertServiceException(() -> answerTxService.restoreAnswer(answer.getId(), null),
                TARGET_RESTORE_LIMIT_EXCEEDED);
        // 断言：占用与状态都没有变化
        assertUsed(0, 0, 1, 0);
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), answerMapper.selectById(answer.getId()).getStatus());

        // mock 数据：新对象还没有提交
        targetMapper.updateById(new SurveyTargetDO().setId(target.getId()).setSubmitCount(0));

        // 调用：恢复
        assertTrue(answerTxService.restoreAnswer(answer.getId(), null));
        // 断言：答卷关联到新对象，并登记次数
        assertEquals(target.getId(), answerMapper.selectById(answer.getId()).getTargetId());
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testRestoreAnswer_targetRemoved() {
        // mock 数据：作废后移除员工，没有重新加入
        answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId()).setUserId(USER_ID));
        answerTxService.invalidAnswer(answer.getId(), "重复");
        removeTarget();

        // 调用，并断言异常
        assertServiceException(() -> answerTxService.restoreAnswer(answer.getId(), null),
                TARGET_NOT_EXISTS);
        // 断言：占用与状态都没有变化
        assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), answerMapper.selectById(answer.getId()).getStatus());
        assertEquals(0, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(0, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    @Test
    public void testRestoreAnswer_screened() {
        // mock 数据
        SurveyAnswerDO screened = buildAnswer(survey.getId(), "q_radio", choice("c"))
                .setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus());
        answerMapper.insert(screened);

        // 调用，并断言异常
        assertServiceException(() -> answerTxService.restoreAnswer(screened.getId(), null),
                ANSWER_SCREENED_CANNOT_RESTORE);
    }

    @Test
    public void testDeleteAnswer_success() {
        // 调用
        answerTxService.deleteAnswer(answer.getId());
        // 断言：有效答卷删除后释放占用
        assertNull(answerMapper.selectById(answer.getId()));
        assertUsed(0, 0, 0, 0);
        verify(webhookLogService).clearRequestBodyByAnswerId(eq(answer.getId()));
    }

    @Test
    public void testDeleteAnswer_invalid() {
        // mock 数据：作废时已释放过
        answerTxService.invalidAnswer(answer.getId(), "重复");
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));

        // 调用
        answerTxService.deleteAnswer(answer.getId());
        // 断言：不重复释放
        assertNull(answerMapper.selectById(answer.getId()));
        assertUsed(1, 0, 0, 0);
    }

    @Test
    public void testUpdateAnswer_success() {
        // 调用：由甲改为乙
        updateAnswer("b");
        // 断言
        SurveyAnswerDO dbAnswer = answerMapper.selectById(answer.getId());
        assertEquals(map("q_radio", choice("b")), dbAnswer.getAnswers());
        assertEquals("", dbAnswer.getUpdater());
        assertUsed(0, 1, 1, 1);
        verify(webhookLogService).createWebhookLogList(any(),
                argThat(log -> map("q_radio", choice("b")).equals(log.getAnswers())),
                eq(SurveyWebhookEventEnum.ANSWER_SUBMIT), eq("update"));

        // 调用：答案没有变化
        updateAnswer("b");
        // 断言：占用没有变化
        assertUsed(0, 1, 1, 1);
    }

    @Test
    public void testUpdateAnswer_quotaFull() {
        // mock 数据
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaB.getId()).setUsedCount(1));

        // 调用，并断言异常
        assertServiceException(() -> updateAnswer("b"), QUOTA_FULL, "1", "乙");
        // 断言：回滚，原名额仍占用
        assertEquals(answer.getAnswers(), answerMapper.selectById(answer.getId()).getAnswers());
        assertUsed(1, 1, 1, 1);
    }

    @Test
    public void testInvalidAnswer_concurrentWithUpdateAnswer() throws Exception {
        for (int i = 0; i < 5; i++) {
            // 调用：作废与自助修改同时进行
            List<Throwable> errors = runConcurrently(2, index -> {
                if (index == 0) {
                    answerTxService.invalidAnswer(answer.getId(), "重复");
                } else {
                    updateAnswer("b");
                }
            });

            // 断言：先改后废，或者作废后不能再改；占用与最终状态一致
            errors.forEach(error -> assertInstanceOf(ServiceException.class, error));
            assertTrue(errors.size() <= 1);
            SurveyAnswerDO dbAnswer = answerMapper.selectById(answer.getId());
            assertEquals(SurveyAnswerStatusEnum.INVALID.getStatus(), dbAnswer.getStatus());
            assertUsed(0, 0, 0, 0);

            // mock 数据：还原，进行下一轮
            answerMapper.updateById(new SurveyAnswerDO().setId(answer.getId())
                    .setStatus(SurveyAnswerStatusEnum.VALID.getStatus()).setAnswers(answer.getAnswers()));
            optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setUsedCount(1));
            optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaB.getId()).setUsedCount(0));
            targetMapper.updateById(new SurveyTargetDO().setId(target.getId()).setSubmitCount(1));
            surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnswerCount(1));
        }
    }

    @Test
    public void testSubmitAnswer_paused() {
        // mock 数据：已暂停，总量也已满
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnswerCount(2)
                .setStatus(SurveyStatusEnum.PAUSED.getStatus()));

        // 调用，并断言异常：不能误报为已达到回收上限
        assertServiceException(() -> answerTxService.submitAnswer(buildAnswerSubmitBO()), PUBLIC_NOT_OPEN, "问卷已停止收集");
        assertServiceException(() -> answerTxService.submitAnswer(buildScreenedSubmitBO()), PUBLIC_NOT_OPEN, "问卷已停止收集");
        // 断言：没有写入
        assertEquals(1L, answerMapper.selectCount());
        assertUsed(1, 0, 1, 2);
    }

    @Test
    public void testSubmitAnswer_anonymousChanged() {
        // mock 数据：问卷已改为匿名，答卷仍按实名提交
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnonymous(true));

        // 调用，并断言异常
        assertServiceException(() -> answerTxService.submitAnswer(buildAnswerSubmitBO()), PUBLIC_VERSION_OUTDATED);
        // 断言：占用没有变化
        assertUsed(1, 0, 1, 1);
    }

    @Test
    public void testSubmitAnswer_totalFull() {
        // mock 数据：仍在收集，总量已满
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setAnswerCount(2));

        // 调用，并断言异常
        assertServiceException(() -> answerTxService.submitAnswer(buildAnswerSubmitBO()), ANSWER_TOTAL_FULL);
        // 断言：占用没有变化
        assertUsed(1, 0, 1, 2);
    }

    @Test
    public void testSubmitAnswer_olderVersion() {
        // mock 数据：线上为版本 2
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setVersion(VERSION + 1));
        optionQuotaMapper.updateById(new SurveyOptionQuotaDO().setId(quotaA.getId()).setLimitCount(100));

        // 调用：按版本 1 提交有效答卷
        answerTxService.submitAnswer(buildAnswerSubmitBO());
        // 断言
        assertUsed(2, 0, 1, 2);

        // 调用：按版本 1 提交甄别淘汰的答卷
        answerTxService.submitAnswer(buildScreenedSubmitBO());
        // 断言：答卷已写入，不占名额与总量
        assertEquals(3L, answerMapper.selectCount());
        assertUsed(2, 0, 1, 2);
    }

    @Test
    public void testSubmitAnswer_concurrentWithCreateQuota() throws Exception {
        // mock 数据：乙没有设置名额，已有 1 份选了甲的答卷
        optionQuotaMapper.deleteByIdAndSurveyIdAndUsedCountZero(quotaB.getId(), survey.getId());
        surveyMapper.updateById(new SurveyDO().setId(survey.getId()).setMaxAnswerCount(100));
        // mock 方法
        when(permissionService.validatePermission(any(), any(), any())).thenReturn(survey);
        // 准备参数
        SurveyOptionQuotaCreateListReqVO.Item item = new SurveyOptionQuotaCreateListReqVO.Item();
        item.setQuestionKey("q_radio").setItemKey("b").setLimitCount(3).setFullStrategy(1);
        SurveyOptionQuotaCreateListReqVO reqVO = new SurveyOptionQuotaCreateListReqVO().setSurveyId(survey.getId())
                .setItems(Collections.singletonList(item));

        // 调用：8 份选了乙的答卷提交的同时，新增乙的名额
        List<Throwable> errors = runConcurrently(9, index -> {
            if (index > 0) {
                answerTxService.submitAnswer(buildAnswerSubmitBO("b", SLOT_B));
                return;
            }
            setLoginUser(USER_ID);
            optionQuotaService.createQuotaList(USER_ID, reqVO);
        });
        // 断言：提交只会因名额已满失败；已占用数与有效答卷数一致，没有漏计
        errors.forEach(error -> assertEquals(QUOTA_FULL.getCode(),
                assertInstanceOf(ServiceException.class, error).getCode()));
        int count = 8 - errors.size();
        assertEquals(count, getQuota(SLOT_B).getUsedCount());
        assertEquals(1L + count, answerMapper.selectCount());
        assertEquals(1 + count, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

    private SurveyOptionQuotaDO getQuota(SurveySlot slot) {
        return optionQuotaMapper.selectListBySurveyIdAndQuestionKeysAndItemKeys(survey.getId(),
                Collections.singletonList(slot.getQuestionKey()), Collections.singletonList(slot.getItemKey())).get(0);
    }

    private SurveyTargetDO createTarget(Integer submitCount) {
        SurveyTargetDO newTarget = new SurveyTargetDO().setSurveyId(survey.getId()).setTargetType(1).setSource(1)
                .setUserId(USER_ID).setSubmitCount(submitCount);
        newTarget.setCreator("");
        targetMapper.insert(newTarget);
        return newTarget;
    }

    private void removeTarget() {
        assertEquals(1, targetMapper.deleteListBySurveyIdAndIdsAndSubmitCountZero(survey.getId(),
                Collections.singletonList(target.getId())));
    }

    private SurveyAnswerSubmitBO buildAnswerSubmitBO() {
        return buildAnswerSubmitBO("a", SLOT_A);
    }

    private SurveyAnswerSubmitBO buildAnswerSubmitBO(String optionKey, SurveySlot slot) {
        return new SurveyAnswerSubmitBO().setSurvey(survey).setSchema(buildSchema())
                .setAnswer(buildAnswer(survey.getId(), "q_radio", choice(optionKey)))
                .setSlots(Collections.singletonList(slot));
    }

    private SurveyAnswerSubmitBO buildScreenedSubmitBO() {
        SurveyAnswerSubmitBO submitBO = buildAnswerSubmitBO("c", null).setSlots(null);
        submitBO.getAnswer().setStatus(SurveyAnswerStatusEnum.SCREENED.getStatus());
        return submitBO;
    }

    /**
     * 模拟公开查询修改答案：锁定问卷后，已作废的答卷不允许修改
     */
    private void updateAnswer(String optionKey) {
        answerTxService.updateAnswer(survey.getId(), answer.getId(), dbAnswer -> {
            if (!SurveyAnswerStatusEnum.VALID.getStatus().equals(dbAnswer.getStatus())) {
                throw exception(ANSWER_NOT_EXISTS);
            }
            return new SurveyAnswerDO().setAnswers(map("q_radio", choice(optionKey)));
        });
    }

    private void assertUsed(int usedA, int usedB, int submitCount, int answerCount) {
        assertEquals(usedA, optionQuotaMapper.selectById(quotaA.getId()).getUsedCount());
        assertEquals(usedB, optionQuotaMapper.selectById(quotaB.getId()).getUsedCount());
        assertEquals(submitCount, targetMapper.selectById(target.getId()).getSubmitCount());
        assertEquals(answerCount, surveyMapper.selectById(survey.getId()).getAnswerCount());
    }

}
