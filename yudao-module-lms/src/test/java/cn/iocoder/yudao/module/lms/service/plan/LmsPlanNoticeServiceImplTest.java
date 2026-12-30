package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticeSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanNoticeDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanNoticeMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanNoticeServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(LmsPlanNoticeServiceImpl.class)
public class LmsPlanNoticeServiceImplTest extends BaseDbUnitTest {

    /**
     * 计划编号
     */
    private static final Long PLAN_ID = 1024L;
    /**
     * 另一计划编号
     */
    private static final Long OTHER_PLAN_ID = 2048L;
    /**
     * 发布人用户编号
     */
    private static final Long PUBLISHER_ID = 1L;
    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 站内信发送失败的学员用户编号
     */
    private static final Long FAIL_STUDENT_ID = 101L;
    /**
     * 站内信模板停用时的学员用户编号
     */
    private static final Long DISABLED_STUDENT_ID = 102L;
    /**
     * 非本计划学员的用户编号
     */
    private static final Long OUTSIDER_ID = 200L;

    @Resource
    private LmsPlanNoticeServiceImpl planNoticeService;

    @Resource
    private LmsPlanNoticeMapper planNoticeMapper;

    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    @BeforeEach
    public void setUp() {
        // mock 方法：计划存在
        LmsPlanDO plan = new LmsPlanDO().setId(PLAN_ID).setName("新员工入职培训");
        when(planService.validatePlanExists(eq(PLAN_ID))).thenReturn(plan);
    }

    @Test
    public void testCreatePlanNotice_success() {
        // 准备参数
        LmsPlanNoticeSaveReqVO createReqVO = buildSaveReqVO().setTop(true);

        // 调用
        Long id = planNoticeService.createPlanNotice(createReqVO, PUBLISHER_ID);
        // 断言：插入公告
        LmsPlanNoticeDO notice = planNoticeMapper.selectById(id);
        assertEquals(PLAN_ID, notice.getPlanId());
        assertEquals("开班须知", notice.getTitle());
        assertEquals("周五 9 点统一开班", notice.getContent());
        assertTrue(notice.getTop());
        assertFalse(notice.getSendNotify());
        assertEquals(0, notice.getNotifyCount());
        assertEquals(PUBLISHER_ID, notice.getPublisherUserId());
        // 断言：回写计划的最新班务公告与发布时间，且没有发送站内信
        verify(planService).updatePlanLatestNotice(eq(PLAN_ID), eq("【开班须知】周五 9 点统一开班"), eq(notice.getCreateTime()));
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testCreatePlanNotice_sendNotify() {
        // mock 方法：三名在训学员，分别发送成功、发送失败、模板停用
        when(planUserService.getTrainingPlanUserList(eq(PLAN_ID))).thenReturn(Arrays.asList(
                new LmsPlanUserDO().setUserId(STUDENT_ID), new LmsPlanUserDO().setUserId(FAIL_STUDENT_ID),
                new LmsPlanUserDO().setUserId(DISABLED_STUDENT_ID)));
        when(notifyMessageSendApi.sendSingleMessageToAdmin(any())).thenAnswer(invocation -> {
            NotifySendSingleToUserReqDTO reqDTO = invocation.getArgument(0);
            if (FAIL_STUDENT_ID.equals(reqDTO.getUserId())) {
                throw new RuntimeException("模拟站内信发送失败");
            }
            return STUDENT_ID.equals(reqDTO.getUserId()) ? 1L : null;
        });
        // 准备参数
        LmsPlanNoticeSaveReqVO createReqVO = buildSaveReqVO().setSendNotify(true);

        // 调用
        Long id = planNoticeService.createPlanNotice(createReqVO, PUBLISHER_ID);
        // 断言：逐个学员发送，单个失败不影响其他学员
        verify(notifyMessageSendApi, times(3)).sendSingleMessageToAdmin(argThat(reqDTO ->
                LmsNotifyTemplateConstants.PLAN_NOTICE.equals(reqDTO.getTemplateCode())
                        && "新员工入职培训".equals(reqDTO.getTemplateParams().get("planName"))
                        && "开班须知".equals(reqDTO.getTemplateParams().get("title"))));
        // 断言：只记录发送成功的人数
        LmsPlanNoticeDO notice = planNoticeMapper.selectById(id);
        assertTrue(notice.getSendNotify());
        assertEquals(1, notice.getNotifyCount());
    }

    @Test
    public void testCreatePlanNotice_sendNotifyQueryFail() {
        // mock 方法：查询在训学员异常
        when(planUserService.getTrainingPlanUserList(eq(PLAN_ID))).thenThrow(new RuntimeException("模拟查询失败"));
        // 准备参数
        LmsPlanNoticeSaveReqVO createReqVO = buildSaveReqVO().setSendNotify(true);

        // 调用
        Long id = planNoticeService.createPlanNotice(createReqVO, PUBLISHER_ID);
        // 断言：通知异常不影响发布，发送成功人数为 0
        LmsPlanNoticeDO notice = planNoticeMapper.selectById(id);
        assertNotNull(notice);
        assertEquals(0, notice.getNotifyCount());
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testCreatePlanNotice_planNotExists() {
        // mock 方法：计划不存在
        when(planService.validatePlanExists(eq(OTHER_PLAN_ID))).thenThrow(exception(PLAN_NOT_EXISTS));
        // 准备参数
        LmsPlanNoticeSaveReqVO createReqVO = buildSaveReqVO().setPlanId(OTHER_PLAN_ID);

        // 调用，并断言异常
        assertServiceException(() -> planNoticeService.createPlanNotice(createReqVO, PUBLISHER_ID), PLAN_NOT_EXISTS);
        // 断言：没有插入公告
        assertEquals(0, planNoticeMapper.selectCount());
    }

    @Test
    public void testUpdatePlanNotice_success() {
        // mock 数据：已发送站内信的公告
        LmsPlanNoticeDO notice = createNotice(PLAN_ID, "旧标题", false);
        // 准备参数
        LmsPlanNoticeSaveReqVO updateReqVO = buildSaveReqVO().setId(notice.getId()).setTitle("新标题")
                .setContent("新内容").setTop(true).setSendNotify(true);

        // 调用
        planNoticeService.updatePlanNotice(updateReqVO);
        // 断言：更新标题、内容与置顶，发送记录不变
        LmsPlanNoticeDO dbNotice = planNoticeMapper.selectById(notice.getId());
        assertEquals("新标题", dbNotice.getTitle());
        assertEquals("新内容", dbNotice.getContent());
        assertTrue(dbNotice.getTop());
        assertTrue(dbNotice.getSendNotify());
        assertEquals(3, dbNotice.getNotifyCount());
        // 断言：按修改后的内容回写计划的最新班务公告，且不重新发送站内信
        verify(planService).updatePlanLatestNotice(eq(PLAN_ID), eq("【新标题】新内容"), eq(dbNotice.getCreateTime()));
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testUpdatePlanNotice_notLatest() {
        // mock 数据：较早的公告，以及最新的公告
        LmsPlanNoticeDO notice = createNotice(PLAN_ID, "旧标题", false);
        LmsPlanNoticeDO latestNotice = createNotice(PLAN_ID, "课程调整", false);
        // 准备参数
        LmsPlanNoticeSaveReqVO updateReqVO = buildSaveReqVO().setId(notice.getId()).setTitle("新标题");

        // 调用
        planNoticeService.updatePlanNotice(updateReqVO);
        // 断言：修改较早的公告时，仍回写最新的公告
        LocalDateTime latestCreateTime = planNoticeMapper.selectById(latestNotice.getId()).getCreateTime();
        verify(planService).updatePlanLatestNotice(eq(PLAN_ID), eq("【课程调整】公告内容"), eq(latestCreateTime));
    }

    @Test
    public void testUpdatePlanNotice_notExists() {
        // 准备参数
        LmsPlanNoticeSaveReqVO updateReqVO = buildSaveReqVO().setId(1L);

        // 调用，并断言异常
        assertServiceException(() -> planNoticeService.updatePlanNotice(updateReqVO), PLAN_NOTICE_NOT_EXISTS);
    }

    @Test
    public void testUpdatePlanNotice_otherPlan() {
        // mock 数据：其他计划的公告
        LmsPlanNoticeDO notice = createNotice(OTHER_PLAN_ID, "旧标题", false);
        // 准备参数
        LmsPlanNoticeSaveReqVO updateReqVO = buildSaveReqVO().setId(notice.getId());

        // 调用，并断言异常
        assertServiceException(() -> planNoticeService.updatePlanNotice(updateReqVO), PLAN_NOTICE_NOT_EXISTS);
        // 断言：公告未修改
        assertEquals("旧标题", planNoticeMapper.selectById(notice.getId()).getTitle());
    }

    @Test
    public void testUpdatePlanNoticeTop() {
        // mock 数据
        LmsPlanNoticeDO notice = createNotice(PLAN_ID, "开班须知", false);

        // 调用：置顶
        planNoticeService.updatePlanNoticeTop(notice.getId(), true);
        // 断言：已置顶
        assertTrue(planNoticeMapper.selectById(notice.getId()).getTop());

        // 调用：取消置顶
        planNoticeService.updatePlanNoticeTop(notice.getId(), false);
        // 断言：已取消置顶
        assertFalse(planNoticeMapper.selectById(notice.getId()).getTop());
    }

    @Test
    public void testUpdatePlanNoticeTop_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> planNoticeService.updatePlanNoticeTop(1L, true), PLAN_NOTICE_NOT_EXISTS);
    }

    @Test
    public void testDeletePlanNotice_success() {
        // mock 数据：较早的公告，以及最新的公告
        LmsPlanNoticeDO notice = createNotice(PLAN_ID, "开班须知", false);
        LmsPlanNoticeDO latestNotice = createNotice(PLAN_ID, "课程调整", false);
        LocalDateTime createTime = planNoticeMapper.selectById(notice.getId()).getCreateTime();

        // 调用：删除最新的公告
        planNoticeService.deletePlanNotice(latestNotice.getId());
        // 断言：只删除指定公告
        assertNull(planNoticeMapper.selectById(latestNotice.getId()));
        assertNotNull(planNoticeMapper.selectById(notice.getId()));
        // 断言：计划的最新班务公告回退为较早的公告
        verify(planService).updatePlanLatestNotice(eq(PLAN_ID), eq("【开班须知】公告内容"), eq(createTime));
    }

    @Test
    public void testDeletePlanNotice_last() {
        // mock 数据：唯一的公告
        LmsPlanNoticeDO notice = createNotice(PLAN_ID, "开班须知", false);

        // 调用
        planNoticeService.deletePlanNotice(notice.getId());
        // 断言：删除最后一条公告时，清空计划的班务公告与发布时间
        assertNull(planNoticeMapper.selectById(notice.getId()));
        verify(planService).updatePlanLatestNotice(eq(PLAN_ID), eq(""), isNull());
    }

    @Test
    public void testDeletePlanNotice_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> planNoticeService.deletePlanNotice(1L), PLAN_NOTICE_NOT_EXISTS);
    }

    @Test
    public void testGetPlanNoticePage() {
        // mock 数据：两条普通公告、一条置顶公告，以及其他计划的公告
        LmsPlanNoticeDO notice = createNotice(PLAN_ID, "开班须知", false);
        LmsPlanNoticeDO topNotice = createNotice(PLAN_ID, "考勤要求", true);
        LmsPlanNoticeDO latestNotice = createNotice(PLAN_ID, "课程调整", false);
        createNotice(OTHER_PLAN_ID, "开班须知", true);

        // 调用：查询计划的全部公告
        PageResult<LmsPlanNoticeDO> pageResult = planNoticeService.getPlanNoticePage(
                new LmsPlanNoticePageReqVO().setPlanId(PLAN_ID));
        // 断言：置顶的排在前面，再按编号倒序
        assertEquals(3, pageResult.getTotal());
        assertEquals(3, pageResult.getList().size());
        assertEquals(Arrays.asList(topNotice.getId(), latestNotice.getId(), notice.getId()),
                convertList(pageResult.getList(), LmsPlanNoticeDO::getId));

        // 调用：按标题模糊查询
        PageResult<LmsPlanNoticeDO> titlePageResult = planNoticeService.getPlanNoticePage(
                new LmsPlanNoticePageReqVO().setPlanId(PLAN_ID).setTitle("开班"));
        // 断言：只返回标题匹配的公告
        assertEquals(1, titlePageResult.getTotal());
        assertEquals(1, titlePageResult.getList().size());
        assertEquals(Collections.singletonList(notice.getId()), convertList(titlePageResult.getList(), LmsPlanNoticeDO::getId));
    }

    @Test
    public void testGetPortalPlanNoticePage_success() {
        // mock 数据
        LmsPlanNoticeDO notice = createNotice(PLAN_ID, "开班须知", false);

        // 调用
        PageResult<LmsPlanNoticeDO> pageResult = planNoticeService.getPortalPlanNoticePage(
                new LmsPlanNoticePageReqVO().setPlanId(PLAN_ID), STUDENT_ID);
        // 断言：校验学员后返回公告
        verify(planUserService).validateActivePlanUser(eq(PLAN_ID), eq(STUDENT_ID));
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(notice.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetPortalPlanNoticePage_noAccess() {
        // mock 方法：不是计划的有效学员
        when(planUserService.validateActivePlanUser(eq(PLAN_ID), eq(OUTSIDER_ID))).thenThrow(exception(PLAN_DISCUSSION_NO_ACCESS));
        // 准备参数
        LmsPlanNoticePageReqVO pageReqVO = new LmsPlanNoticePageReqVO().setPlanId(PLAN_ID);

        // 调用，并断言异常
        assertServiceException(() -> planNoticeService.getPortalPlanNoticePage(pageReqVO, OUTSIDER_ID), PLAN_DISCUSSION_NO_ACCESS);
    }

    private static LmsPlanNoticeSaveReqVO buildSaveReqVO() {
        return new LmsPlanNoticeSaveReqVO().setPlanId(PLAN_ID).setTitle("开班须知").setContent("周五 9 点统一开班");
    }

    private LmsPlanNoticeDO createNotice(Long planId, String title, Boolean top) {
        LmsPlanNoticeDO notice = new LmsPlanNoticeDO().setPlanId(planId).setTitle(title).setContent("公告内容")
                .setTop(top).setSendNotify(true).setNotifyCount(3).setPublisherUserId(PUBLISHER_ID);
        planNoticeMapper.insert(notice);
        return notice;
    }

}
