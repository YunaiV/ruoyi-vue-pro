package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDiscussionDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanDiscussionMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link LmsPlanDiscussionServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(LmsPlanDiscussionServiceImpl.class)
public class LmsPlanDiscussionServiceImplTest extends BaseDbUnitTest {

    /**
     * 计划编号
     */
    private static final Long PLAN_ID = 1024L;
    /**
     * 负责人用户编号
     */
    private static final Long OWNER_ID = 1L;
    /**
     * 协作者/助教用户编号
     */
    private static final Long ASSISTANT_ID = 2L;
    /**
     * 学员用户编号
     */
    private static final Long STUDENT_ID = 100L;
    /**
     * 另一学员用户编号
     */
    private static final Long OTHER_STUDENT_ID = 101L;
    /**
     * 非本计划成员的用户编号
     */
    private static final Long OUTSIDER_ID = 200L;

    @Resource
    private LmsPlanDiscussionServiceImpl discussionService;

    @Resource
    private LmsPlanDiscussionMapper discussionMapper;

    @MockitoBean
    private LmsPlanService planService;
    @MockitoBean
    private LmsPlanUserService planUserService;
    @MockitoBean
    private AdminUserApi adminUserApi;
    @MockitoBean
    private NotifyMessageSendApi notifyMessageSendApi;

    @BeforeEach
    public void setUp() {
        // mock 方法：计划存在，有负责人、助教与两名有效学员；非成员没有学员端权限
        LmsPlanDO plan = new LmsPlanDO().setId(PLAN_ID).setName("新员工入职培训")
                .setOwnerUserId(OWNER_ID).setAssistantUserIds(Collections.singletonList(ASSISTANT_ID));
        when(planService.validatePlanExists(eq(PLAN_ID))).thenReturn(plan);
        when(planUserService.getActivePlanUserListByPlanId(eq(PLAN_ID))).thenReturn(Arrays.asList(
                new LmsPlanUserDO().setPlanId(PLAN_ID).setUserId(STUDENT_ID),
                new LmsPlanUserDO().setPlanId(PLAN_ID).setUserId(OTHER_STUDENT_ID)));
        when(planUserService.validateActivePlanUser(eq(PLAN_ID), eq(OUTSIDER_ID))).thenThrow(exception(PLAN_DISCUSSION_NO_ACCESS));
    }

    @Test
    public void testCreateDiscussion_topic() {
        // 调用
        Long id = discussionService.createDiscussion(buildCreateReqVO(null, null), true, STUDENT_ID);
        // 断言
        LmsPlanDiscussionDO topic = discussionMapper.selectById(id);
        assertEquals(PLAN_ID, topic.getPlanId());
        assertEquals(LmsPlanDiscussionDO.PARENT_ID_TOPIC, topic.getParentId());
        assertEquals(STUDENT_ID, topic.getUserId());
        assertEquals("第一周学习心得", topic.getTitle());
        assertEquals("大家第一周的课程都学完了吗？", topic.getContent());
        assertTrue(topic.getMentionUserIds().isEmpty());
        assertEquals(0, topic.getReplyCount());
        assertNotNull(topic.getLastReplyTime());
        assertFalse(topic.getTop());
        assertFalse(topic.getHidden());
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testCreateDiscussion_reply() {
        // mock 数据
        Long topicId = createTopic(STUDENT_ID);

        // 调用
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        // 断言：回复挂在主题下
        LmsPlanDiscussionDO reply = discussionMapper.selectById(replyId);
        assertEquals(topicId, reply.getParentId());
        assertEquals(OTHER_STUDENT_ID, reply.getUserId());
        assertEquals("", reply.getTitle());
        assertNull(reply.getLastReplyTime());
        // 断言：主题的回复数加一，并更新最近回复时间
        LmsPlanDiscussionDO topic = discussionMapper.selectById(topicId);
        assertEquals(1, topic.getReplyCount());
        assertNotNull(topic.getLastReplyTime());
    }

    @Test
    public void testCreateDiscussion_mention() {
        // mock 方法：发布人昵称
        when(adminUserApi.getUser(eq(STUDENT_ID))).thenReturn(new AdminUserRespDTO().setId(STUDENT_ID).setNickname("张三"));
        // 准备参数：提及负责人、本人、非成员、助教，以及重复的负责人
        List<Long> mentionUserIds = Arrays.asList(OWNER_ID, STUDENT_ID, OUTSIDER_ID, ASSISTANT_ID, OWNER_ID);

        // 调用
        Long id = discussionService.createDiscussion(buildCreateReqVO(null, mentionUserIds), true, STUDENT_ID);
        // 断言：只保留计划成员，去重且排除本人
        LmsPlanDiscussionDO topic = discussionMapper.selectById(id);
        assertEquals(Arrays.asList(OWNER_ID, ASSISTANT_ID), topic.getMentionUserIds());
        // 断言：只通知提及的计划成员
        verify(notifyMessageSendApi, times(2)).sendSingleMessageToAdmin(any());
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(reqDTO -> OWNER_ID.equals(reqDTO.getUserId())
                && LmsNotifyTemplateConstants.PLAN_DISCUSSION_MENTION.equals(reqDTO.getTemplateCode())
                && "张三".equals(reqDTO.getTemplateParams().get("senderName"))
                && "新员工入职培训".equals(reqDTO.getTemplateParams().get("planName"))));
        verify(notifyMessageSendApi).sendSingleMessageToAdmin(argThat(reqDTO -> ASSISTANT_ID.equals(reqDTO.getUserId())));
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(argThat(reqDTO -> STUDENT_ID.equals(reqDTO.getUserId())));
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(argThat(reqDTO -> OUTSIDER_ID.equals(reqDTO.getUserId())));
    }

    @Test
    public void testCreateDiscussion_mentionSendFail() {
        // mock 方法：站内信发送失败
        when(notifyMessageSendApi.sendSingleMessageToAdmin(any())).thenThrow(new RuntimeException("模拟站内信发送失败"));
        // 准备参数
        LmsPlanDiscussionCreateReqVO createReqVO = buildCreateReqVO(null, Arrays.asList(OWNER_ID, ASSISTANT_ID));

        // 调用
        Long id = discussionService.createDiscussion(createReqVO, true, STUDENT_ID);
        // 断言：发送失败不影响发布，且继续通知其他成员
        assertNotNull(discussionMapper.selectById(id));
        verify(notifyMessageSendApi, times(2)).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testCreateDiscussion_mentionSenderFail() {
        // mock 方法：查询发布人异常
        when(adminUserApi.getUser(eq(STUDENT_ID))).thenThrow(new RuntimeException("模拟查询用户失败"));
        // 准备参数
        LmsPlanDiscussionCreateReqVO createReqVO = buildCreateReqVO(null, Collections.singletonList(OWNER_ID));

        // 调用
        Long id = discussionService.createDiscussion(createReqVO, true, STUDENT_ID);
        // 断言：通知异常不影响发布
        assertNotNull(discussionMapper.selectById(id));
        verify(notifyMessageSendApi, never()).sendSingleMessageToAdmin(any());
    }

    @Test
    public void testCreateDiscussion_noAccess() {
        // 准备参数
        LmsPlanDiscussionCreateReqVO createReqVO = buildCreateReqVO(null, null);

        // 调用，并断言异常：非计划学员不能参与讨论
        assertServiceException(() -> discussionService.createDiscussion(createReqVO, true, OUTSIDER_ID), PLAN_DISCUSSION_NO_ACCESS);
        // 断言：没有插入讨论
        assertEquals(0, discussionMapper.selectCount());
    }

    @Test
    public void testCreateDiscussion_replyHiddenTopic() {
        // mock 数据：已隐藏的主题
        Long topicId = createTopic(STUDENT_ID);
        discussionService.updateDiscussionHidden(topicId, true);
        // 准备参数
        LmsPlanDiscussionCreateReqVO createReqVO = buildCreateReqVO(topicId, null);

        // 调用，并断言异常
        assertServiceException(() -> discussionService.createDiscussion(createReqVO, true, OTHER_STUDENT_ID), PLAN_DISCUSSION_HIDDEN);
        // 断言：主题的回复数不变
        assertEquals(0, discussionMapper.selectById(topicId).getReplyCount());
    }

    @Test
    public void testCreateDiscussion_replyToReply() {
        // mock 数据
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        // 准备参数
        LmsPlanDiscussionCreateReqVO createReqVO = buildCreateReqVO(replyId, null);

        // 调用，并断言异常：只能回复主题
        assertServiceException(() -> discussionService.createDiscussion(createReqVO, true, STUDENT_ID), PLAN_DISCUSSION_NOT_TOPIC);
    }

    @Test
    public void testUpdateDiscussionTop_success() {
        // mock 数据
        Long topicId = createTopic(STUDENT_ID);

        // 调用
        discussionService.updateDiscussionTop(topicId, true);
        // 断言
        assertTrue(discussionMapper.selectById(topicId).getTop());
    }

    @Test
    public void testUpdateDiscussionTop_notTopic() {
        // mock 数据
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);

        // 调用，并断言异常：回复不能置顶
        assertServiceException(() -> discussionService.updateDiscussionTop(replyId, true), PLAN_DISCUSSION_NOT_TOPIC);
        // 断言：回复未置顶
        assertFalse(discussionMapper.selectById(replyId).getTop());
    }

    @Test
    public void testUpdateDiscussionTop_hidden() {
        // mock 数据：已隐藏的主题
        Long topicId = createTopic(STUDENT_ID);
        discussionService.updateDiscussionHidden(topicId, true);

        // 调用，并断言异常：已隐藏的主题不能置顶
        assertServiceException(() -> discussionService.updateDiscussionTop(topicId, true), PLAN_DISCUSSION_HIDDEN);
        // 断言：主题未置顶
        assertFalse(discussionMapper.selectById(topicId).getTop());

        // 调用：取消置顶不受隐藏限制
        discussionService.updateDiscussionTop(topicId, false);
        // 断言
        assertFalse(discussionMapper.selectById(topicId).getTop());
    }

    @Test
    public void testUpdateDiscussionHidden_reply() {
        // mock 数据：主题下两条回复
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        Long latestReplyId = createReply(topicId, STUDENT_ID);
        LmsPlanDiscussionDO topic = discussionMapper.selectById(topicId);
        LmsPlanDiscussionDO reply = discussionMapper.selectById(replyId);
        LmsPlanDiscussionDO latestReply = discussionMapper.selectById(latestReplyId);

        // 调用：隐藏最新的回复
        discussionService.updateDiscussionHidden(latestReplyId, true);
        // 断言：主题的回复数减一，最近回复时间回退为上一条回复
        assertTrue(discussionMapper.selectById(latestReplyId).getHidden());
        assertTopicReplyStat(topicId, 1, reply.getCreateTime());

        // 调用：重复隐藏
        discussionService.updateDiscussionHidden(latestReplyId, true);
        // 断言：状态没有变化，主题不变
        assertTopicReplyStat(topicId, 1, reply.getCreateTime());

        // 调用：隐藏剩下的回复
        discussionService.updateDiscussionHidden(replyId, true);
        // 断言：没有未隐藏的回复，最近回复时间回退为主题的发布时间
        assertTopicReplyStat(topicId, 0, topic.getCreateTime());

        // 调用：恢复最新的回复
        discussionService.updateDiscussionHidden(latestReplyId, false);
        // 断言：主题的回复数加一，最近回复时间为该回复的发布时间
        assertFalse(discussionMapper.selectById(latestReplyId).getHidden());
        assertTopicReplyStat(topicId, 1, latestReply.getCreateTime());
    }

    @Test
    public void testUpdateDiscussionHidden_topic() {
        // mock 数据：置顶的主题
        Long topicId = createTopic(STUDENT_ID);
        discussionService.updateDiscussionTop(topicId, true);

        // 调用
        discussionService.updateDiscussionHidden(topicId, true);
        // 断言：隐藏主题时，同时取消置顶
        LmsPlanDiscussionDO topic = discussionMapper.selectById(topicId);
        assertTrue(topic.getHidden());
        assertFalse(topic.getTop());
    }

    @Test
    public void testDeleteDiscussion_adminCascade() {
        // mock 数据：主题下两条回复，以及另一个主题
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        Long otherReplyId = createReply(topicId, STUDENT_ID);
        Long otherTopicId = createTopic(OTHER_STUDENT_ID);

        // 调用：管理端可以删除他人的主题
        discussionService.deleteDiscussion(topicId, false, OWNER_ID);
        // 断言：主题与回复一并删除，不影响其他主题
        assertNull(discussionMapper.selectById(topicId));
        assertNull(discussionMapper.selectById(replyId));
        assertNull(discussionMapper.selectById(otherReplyId));
        assertNotNull(discussionMapper.selectById(otherTopicId));
    }

    @Test
    public void testDeleteDiscussion_ownReply() {
        // mock 数据：主题下两条回复
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, STUDENT_ID);
        Long latestReplyId = createReply(topicId, OTHER_STUDENT_ID);
        LmsPlanDiscussionDO reply = discussionMapper.selectById(replyId);

        // 调用：学员删除本人最新的回复
        discussionService.deleteDiscussion(latestReplyId, true, OTHER_STUDENT_ID);
        // 断言：回复删除，主题的回复数减一，最近回复时间回退为上一条回复
        assertNull(discussionMapper.selectById(latestReplyId));
        assertTopicReplyStat(topicId, 1, reply.getCreateTime());
    }

    @Test
    public void testDeleteDiscussion_hiddenReply() {
        // mock 数据：主题下一条已隐藏的回复
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        discussionService.updateDiscussionHidden(replyId, true);
        LmsPlanDiscussionDO topic = discussionMapper.selectById(topicId);

        // 调用：管理端删除已隐藏的回复
        discussionService.deleteDiscussion(replyId, false, OWNER_ID);
        // 断言：回复删除，主题的回复数与最近回复时间不变
        assertNull(discussionMapper.selectById(replyId));
        assertTopicReplyStat(topicId, 0, topic.getCreateTime());
    }

    @Test
    public void testDeleteDiscussion_denied() {
        // mock 数据
        Long topicId = createTopic(STUDENT_ID);

        // 调用，并断言异常：学员不能删除他人的讨论
        assertServiceException(() -> discussionService.deleteDiscussion(topicId, true, OTHER_STUDENT_ID),
                PLAN_DISCUSSION_DELETE_DENIED);
        // 断言：主题未删除
        assertNotNull(discussionMapper.selectById(topicId));
    }

    @Test
    public void testDeleteDiscussion_portalNoAccess() {
        // mock 数据：学员发布的回复
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        // mock 方法：学员已退班
        when(planUserService.validateActivePlanUser(eq(PLAN_ID), eq(OTHER_STUDENT_ID))).thenThrow(exception(PLAN_DISCUSSION_NO_ACCESS));

        // 调用，并断言异常：已退班的学员不能删除讨论
        assertServiceException(() -> discussionService.deleteDiscussion(replyId, true, OTHER_STUDENT_ID),
                PLAN_DISCUSSION_NO_ACCESS);
        // 断言：回复未删除，主题的回复数不变
        assertNotNull(discussionMapper.selectById(replyId));
        assertEquals(1, discussionMapper.selectById(topicId).getReplyCount());
    }

    @Test
    public void testDeleteDiscussion_portalHidden() {
        // mock 数据：学员发布、已被隐藏的回复
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        discussionService.updateDiscussionHidden(replyId, true);

        // 调用，并断言异常：学员不能删除被隐藏的讨论
        assertServiceException(() -> discussionService.deleteDiscussion(replyId, true, OTHER_STUDENT_ID),
                PLAN_DISCUSSION_HIDDEN);
        // 断言：回复未删除
        assertNotNull(discussionMapper.selectById(replyId));
    }

    @Test
    public void testGetTopicPage() {
        // mock 数据：一个普通主题、一个置顶主题、一个隐藏主题
        Long topicId = createTopic(STUDENT_ID);
        Long topTopicId = createTopic(OTHER_STUDENT_ID);
        discussionService.updateDiscussionTop(topTopicId, true);
        Long hiddenTopicId = createTopic(STUDENT_ID);
        discussionService.updateDiscussionHidden(hiddenTopicId, true);

        // 调用：学员端
        PageResult<LmsPlanDiscussionDO> portalPageResult = discussionService.getTopicPage(
                new LmsPlanDiscussionPageReqVO().setPlanId(PLAN_ID), true, STUDENT_ID);
        // 断言：置顶的排在前面，不返回隐藏的主题
        assertEquals(2, portalPageResult.getTotal());
        assertEquals(2, portalPageResult.getList().size());
        assertEquals(Arrays.asList(topTopicId, topicId), convertList(portalPageResult.getList(), LmsPlanDiscussionDO::getId));

        // 调用：管理端
        PageResult<LmsPlanDiscussionDO> adminPageResult = discussionService.getTopicPage(
                new LmsPlanDiscussionPageReqVO().setPlanId(PLAN_ID), false, OWNER_ID);
        // 断言：返回隐藏的主题，再按最近回复时间倒序
        assertEquals(3, adminPageResult.getTotal());
        assertEquals(3, adminPageResult.getList().size());
        assertEquals(Arrays.asList(topTopicId, hiddenTopicId, topicId), convertList(adminPageResult.getList(), LmsPlanDiscussionDO::getId));

        // 调用：管理端只查询隐藏的主题
        PageResult<LmsPlanDiscussionDO> hiddenPageResult = discussionService.getTopicPage(
                new LmsPlanDiscussionPageReqVO().setPlanId(PLAN_ID).setHidden(true), false, OWNER_ID);
        // 断言
        assertEquals(1, hiddenPageResult.getTotal());
        assertEquals(1, hiddenPageResult.getList().size());
        assertEquals(hiddenTopicId, hiddenPageResult.getList().get(0).getId());
    }

    @Test
    public void testGetTopicPage_keyword() {
        // mock 数据：标题匹配的主题、内容匹配的主题，以及不匹配的主题
        Long titleTopicId = discussionService.createDiscussion(buildCreateReqVO(null, null).setTitle("考勤问题"), true, STUDENT_ID);
        Long contentTopicId = discussionService.createDiscussion(buildCreateReqVO(null, null).setContent("请问考勤怎么补签？"),
                true, STUDENT_ID);
        createTopic(STUDENT_ID);
        // 准备参数
        LmsPlanDiscussionPageReqVO pageReqVO = new LmsPlanDiscussionPageReqVO().setPlanId(PLAN_ID).setKeyword("考勤");

        // 调用
        PageResult<LmsPlanDiscussionDO> pageResult = discussionService.getTopicPage(pageReqVO, true, STUDENT_ID);
        // 断言：按标题或内容匹配
        assertEquals(2, pageResult.getTotal());
        assertEquals(2, pageResult.getList().size());
        assertEquals(Arrays.asList(contentTopicId, titleTopicId), convertList(pageResult.getList(), LmsPlanDiscussionDO::getId));
    }

    @Test
    public void testGetTopicPage_noAccess() {
        // 准备参数
        LmsPlanDiscussionPageReqVO pageReqVO = new LmsPlanDiscussionPageReqVO().setPlanId(PLAN_ID);

        // 调用，并断言异常
        assertServiceException(() -> discussionService.getTopicPage(pageReqVO, true, OUTSIDER_ID), PLAN_DISCUSSION_NO_ACCESS);
    }

    @Test
    public void testGetReplyList() {
        // mock 数据：主题下一条普通回复、一条隐藏回复
        Long topicId = createTopic(STUDENT_ID);
        Long replyId = createReply(topicId, OTHER_STUDENT_ID);
        Long hiddenReplyId = createReply(topicId, STUDENT_ID);
        discussionService.updateDiscussionHidden(hiddenReplyId, true);

        // 调用：学员端
        List<LmsPlanDiscussionDO> portalList = discussionService.getReplyList(topicId, true, STUDENT_ID);
        // 断言：不返回隐藏的回复
        assertEquals(Collections.singletonList(replyId), convertList(portalList, LmsPlanDiscussionDO::getId));

        // 调用：管理端
        List<LmsPlanDiscussionDO> adminList = discussionService.getReplyList(topicId, false, OWNER_ID);
        // 断言：返回全部回复，按编号升序
        assertEquals(Arrays.asList(replyId, hiddenReplyId), convertList(adminList, LmsPlanDiscussionDO::getId));
    }

    @Test
    public void testGetReplyList_hiddenTopic() {
        // mock 数据：已隐藏的主题
        Long topicId = createTopic(STUDENT_ID);
        discussionService.updateDiscussionHidden(topicId, true);

        // 调用，并断言异常：学员端不能查看隐藏主题的回复
        assertServiceException(() -> discussionService.getReplyList(topicId, true, STUDENT_ID), PLAN_DISCUSSION_HIDDEN);
    }

    @Test
    public void testGetMentionableMemberUserIds() {
        // mock 方法：助教同时也是计划学员
        when(planUserService.getActivePlanUserListByPlanId(eq(PLAN_ID))).thenReturn(Arrays.asList(
                new LmsPlanUserDO().setPlanId(PLAN_ID).setUserId(STUDENT_ID),
                new LmsPlanUserDO().setPlanId(PLAN_ID).setUserId(ASSISTANT_ID)));

        // 调用：学员端
        List<Long> portalUserIds = discussionService.getMentionableMemberUserIds(PLAN_ID, true, STUDENT_ID);
        // 断言：负责人与助教，已去重，且不包含本人
        assertEquals(Arrays.asList(OWNER_ID, ASSISTANT_ID), portalUserIds);

        // 调用：管理端
        List<Long> adminUserIds = discussionService.getMentionableMemberUserIds(PLAN_ID, false, OWNER_ID);
        // 断言：助教与学员，已去重，且不包含本人
        assertEquals(Arrays.asList(ASSISTANT_ID, STUDENT_ID), adminUserIds);
    }

    @Test
    public void testGetMentionableMemberUserIds_noAccess() {
        // 调用，并断言异常
        assertServiceException(() -> discussionService.getMentionableMemberUserIds(PLAN_ID, true, OUTSIDER_ID),
                PLAN_DISCUSSION_NO_ACCESS);
    }

    private static LmsPlanDiscussionCreateReqVO buildCreateReqVO(Long parentId, List<Long> mentionUserIds) {
        return new LmsPlanDiscussionCreateReqVO().setPlanId(PLAN_ID).setParentId(parentId)
                .setTitle(parentId == null ? "第一周学习心得" : null).setContent("大家第一周的课程都学完了吗？")
                .setMentionUserIds(mentionUserIds);
    }

    private Long createTopic(Long userId) {
        return discussionService.createDiscussion(buildCreateReqVO(null, null), true, userId);
    }

    private Long createReply(Long topicId, Long userId) {
        return discussionService.createDiscussion(buildCreateReqVO(topicId, null), true, userId);
    }

    private void assertTopicReplyStat(Long topicId, int replyCount, LocalDateTime lastReplyTime) {
        LmsPlanDiscussionDO topic = discussionMapper.selectById(topicId);
        assertEquals(replyCount, topic.getReplyCount());
        assertEquals(lastReplyTime, topic.getLastReplyTime());
    }

}
