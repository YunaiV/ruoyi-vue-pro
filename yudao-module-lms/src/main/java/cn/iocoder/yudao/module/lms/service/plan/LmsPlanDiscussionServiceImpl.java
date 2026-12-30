package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDiscussionDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanDiscussionMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.*;

/**
 * LMS 培训计划讨论 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsPlanDiscussionServiceImpl implements LmsPlanDiscussionService {

    /**
     * 提及站内信中讨论内容的最大长度，超出部分截断
     */
    private static final int MENTION_CONTENT_MAX_LENGTH = 100;

    @Resource
    private LmsPlanDiscussionMapper discussionMapper;

    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createDiscussion(LmsPlanDiscussionCreateReqVO createReqVO, boolean portalMode, Long userId) {
        // 1.1 校验计划存在；学员端还需是计划的有效学员
        LmsPlanDO plan = validatePlanAccess(createReqVO.getPlanId(), portalMode, userId);
        // 1.2 回复时，校验所属主题属于该计划，且未隐藏
        LmsPlanDiscussionDO topic = null;
        if (ObjUtil.defaultIfNull(createReqVO.getParentId(), LmsPlanDiscussionDO.PARENT_ID_TOPIC) > 0) {
            topic = validateDiscussionExists(createReqVO.getParentId());
            if (ObjUtil.notEqual(topic.getPlanId(), plan.getId())) {
                throw exception(PLAN_DISCUSSION_NOT_EXISTS);
            }
            validateTopicVisible(topic);
        }
        // 1.3 过滤提及的用户：只保留计划成员，且排除本人
        List<Long> mentionUserIds = filterMentionUserIds(plan, createReqVO.getMentionUserIds(), userId);

        // 2.1 插入主题或回复
        LocalDateTime now = LocalDateTime.now();
        LmsPlanDiscussionDO discussion = new LmsPlanDiscussionDO().setPlanId(plan.getId())
                .setParentId(topic == null ? LmsPlanDiscussionDO.PARENT_ID_TOPIC : topic.getId()).setUserId(userId)
                .setTitle(topic == null ? StrUtil.trim(createReqVO.getTitle()) : StrUtil.EMPTY)
                .setContent(createReqVO.getContent()).setMentionUserIds(mentionUserIds)
                .setReplyCount(0).setLastReplyTime(topic == null ? now : null)
                .setTop(false).setHidden(false);
        discussionMapper.insert(discussion);
        // 2.2 回复时，累加主题的回复数，并更新最近回复时间；主题刚好被删除时，回滚回复
        if (topic != null) {
            int updateCount = discussionMapper.updateReplyCountIncr(topic.getId(), 1, now);
            if (updateCount == 0) {
                throw exception(PLAN_DISCUSSION_NOT_EXISTS);
            }
        }

        // 3. 提交后，通知提及的用户
        if (CollUtil.isNotEmpty(mentionUserIds)) {
            JdbcUtils.executeAfterCommit(() -> sendMentionMessages(plan, discussion));
        }
        return discussion.getId();
    }

    @VisibleForTesting
    LmsPlanDO validatePlanAccess(Long planId, boolean portalMode, Long userId) {
        // 1. 校验计划存在
        LmsPlanDO plan = planService.validatePlanExists(planId);
        // 2. 学员端，校验是计划的有效学员
        if (portalMode) {
            planUserService.validateActivePlanUser(planId, userId);
        }
        return plan;
    }

    @VisibleForTesting
    LmsPlanDiscussionDO validateDiscussionExists(Long id) {
        LmsPlanDiscussionDO discussion = discussionMapper.selectById(id);
        if (discussion == null) {
            throw exception(PLAN_DISCUSSION_NOT_EXISTS);
        }
        return discussion;
    }

    @VisibleForTesting
    static void validateTopic(LmsPlanDiscussionDO discussion) {
        if (ObjUtil.notEqual(discussion.getParentId(), LmsPlanDiscussionDO.PARENT_ID_TOPIC)) {
            throw exception(PLAN_DISCUSSION_NOT_TOPIC);
        }
    }

    @VisibleForTesting
    static void validateTopicVisible(LmsPlanDiscussionDO discussion) {
        validateTopic(discussion);
        if (Boolean.TRUE.equals(discussion.getHidden())) {
            throw exception(PLAN_DISCUSSION_HIDDEN);
        }
    }

    private static boolean isTopic(LmsPlanDiscussionDO discussion) {
        return LmsPlanDiscussionDO.PARENT_ID_TOPIC.equals(discussion.getParentId());
    }

    /**
     * 过滤提及的用户：去重，只保留计划成员，且排除发布人本人
     *
     * @param plan           培训计划
     * @param mentionUserIds 提及的用户编号列表
     * @param userId         发布人用户编号
     * @return 过滤后的用户编号列表
     */
    @VisibleForTesting
    List<Long> filterMentionUserIds(LmsPlanDO plan, List<Long> mentionUserIds, Long userId) {
        if (CollUtil.isEmpty(mentionUserIds)) {
            return Collections.emptyList();
        }
        Set<Long> memberUserIds = CollUtil.newHashSet(getMemberUserIds(plan));
        return filterList(CollUtil.distinct(mentionUserIds),
                mentionUserId -> ObjUtil.notEqual(mentionUserId, userId) && memberUserIds.contains(mentionUserId));
    }

    /**
     * 获得计划成员的用户编号列表：负责人、协作者/助教与有效学员，已去重
     *
     * @param plan 培训计划
     * @return 用户编号列表
     */
    private List<Long> getMemberUserIds(LmsPlanDO plan) {
        List<Long> userIds = new ArrayList<>();
        userIds.add(plan.getOwnerUserId());
        userIds.addAll(CollUtil.emptyIfNull(plan.getAssistantUserIds()));
        List<LmsPlanUserDO> planUsers = planUserService.getActivePlanUserListByPlanId(plan.getId());
        userIds.addAll(convertList(planUsers, LmsPlanUserDO::getUserId));
        return CollUtil.distinct(CollUtil.removeNull(userIds));
    }

    /**
     * 逐个向提及的用户发送站内信；单个用户发送失败，不影响其他用户
     *
     * 在事务提交后执行，任何异常只记录日志，不影响发布结果
     *
     * @param plan       培训计划
     * @param discussion 讨论
     */
    private void sendMentionMessages(LmsPlanDO plan, LmsPlanDiscussionDO discussion) {
        try {
            AdminUserRespDTO sender = adminUserApi.getUser(discussion.getUserId());
            Map<String, Object> templateParams = MapUtil.<String, Object>builder("senderName", sender != null ? sender.getNickname() : "")
                    .put("planName", plan.getName())
                    .put("content", StrUtil.maxLength(discussion.getContent(), MENTION_CONTENT_MAX_LENGTH)).build();
            for (Long mentionUserId : discussion.getMentionUserIds()) {
                sendMentionMessage(discussion, mentionUserId, templateParams);
            }
        } catch (Exception ex) {
            log.error("[sendMentionMessages][讨论({}) 发送提及站内信失败]", discussion.getId(), ex);
        }
    }

    /**
     * 向单个用户发送提及站内信
     *
     * @param discussion     讨论
     * @param mentionUserId  提及的用户编号
     * @param templateParams 站内信模板参数
     */
    private void sendMentionMessage(LmsPlanDiscussionDO discussion, Long mentionUserId, Map<String, Object> templateParams) {
        try {
            notifyMessageSendApi.sendSingleMessageToAdmin(new NotifySendSingleToUserReqDTO().setUserId(mentionUserId)
                    .setTemplateCode(LmsNotifyTemplateConstants.PLAN_DISCUSSION_MENTION).setTemplateParams(templateParams));
        } catch (Exception ex) {
            log.error("[sendMentionMessage][讨论({}) 用户({}) 发送提及站内信失败]", discussion.getId(), mentionUserId, ex);
        }
    }

    @Override
    public void updateDiscussionTop(Long id, Boolean top) {
        // 1. 校验是主题；已隐藏的主题不允许置顶
        LmsPlanDiscussionDO discussion = validateDiscussionExists(id);
        validateTopic(discussion);
        if (Boolean.TRUE.equals(top) && Boolean.TRUE.equals(discussion.getHidden())) {
            throw exception(PLAN_DISCUSSION_HIDDEN);
        }

        // 2. 更新置顶
        LmsPlanDiscussionDO updateObj = new LmsPlanDiscussionDO().setId(id).setTop(top);
        discussionMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateDiscussionHidden(Long id, Boolean hidden) {
        // 1. 校验存在；状态没有变化时，无需更新
        LmsPlanDiscussionDO discussion = validateDiscussionExists(id);
        if (ObjUtil.equal(discussion.getHidden(), hidden)) {
            return;
        }

        // 2. 按原状态更新，避免并发时重复处理；隐藏主题时，同时取消置顶
        boolean topic = isTopic(discussion);
        LmsPlanDiscussionDO updateObj = new LmsPlanDiscussionDO().setHidden(hidden);
        if (topic && Boolean.TRUE.equals(hidden)) {
            updateObj.setTop(false);
        }
        int updateCount = discussionMapper.updateByIdAndHidden(id, discussion.getHidden(), updateObj);
        if (updateCount == 0 || topic) {
            return;
        }

        // 3. 回复的隐藏状态变化时，刷新主题的回复数与最近回复时间
        refreshTopicReplyStat(discussion.getParentId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteDiscussion(Long id, boolean portalMode, Long userId) {
        // 1. 校验存在；学员端还需校验可删除
        LmsPlanDiscussionDO discussion = validateDiscussionExists(id);
        if (portalMode) {
            validatePortalDiscussionDeletable(discussion, userId);
        }

        // 2. 删除主题时，一并删除其下的回复
        if (isTopic(discussion)) {
            discussionMapper.deleteById(id);
            discussionMapper.deleteListByParentId(id);
            return;
        }

        // 3.1 删除回复；按原隐藏状态删除，状态已被并发修改时不删除
        int deleteCount = discussionMapper.deleteByIdAndHidden(id, discussion.getHidden());
        if (deleteCount == 0) {
            throw exception(PLAN_DISCUSSION_NOT_EXISTS);
        }
        // 3.2 刷新主题的回复数与最近回复时间
        refreshTopicReplyStat(discussion.getParentId());
    }

    @VisibleForTesting
    void validatePortalDiscussionDeletable(LmsPlanDiscussionDO discussion, Long userId) {
        // 1. 校验是计划的有效学员
        planUserService.validateActivePlanUser(discussion.getPlanId(), userId);
        // 2. 校验是本人发布的讨论
        if (ObjUtil.notEqual(discussion.getUserId(), userId)) {
            throw exception(PLAN_DISCUSSION_DELETE_DENIED);
        }
        // 3. 校验未被隐藏；被治理屏蔽的内容，学员不能自行删除
        if (Boolean.TRUE.equals(discussion.getHidden())) {
            throw exception(PLAN_DISCUSSION_HIDDEN);
        }
    }

    /**
     * 按未隐藏的回复，刷新主题的回复数与最近回复时间；没有未隐藏的回复时，最近回复时间回退为主题的发布时间
     *
     * @param topicId 讨论主题编号
     */
    private void refreshTopicReplyStat(Long topicId) {
        // 1. 查询主题；主题已被删除时，无需刷新
        LmsPlanDiscussionDO topic = discussionMapper.selectById(topicId);
        if (topic == null) {
            return;
        }

        // 2. 统计未隐藏的回复，并更新主题
        Long replyCount = discussionMapper.selectCountByParentIdAndHidden(topicId, false);
        LocalDateTime lastReplyTime = discussionMapper.selectLatestVisibleReplyTimeByParentId(topicId);
        LmsPlanDiscussionDO updateObj = new LmsPlanDiscussionDO().setId(topicId).setReplyCount(replyCount.intValue())
                .setLastReplyTime(ObjUtil.defaultIfNull(lastReplyTime, topic.getCreateTime()));
        discussionMapper.updateById(updateObj);
    }

    @Override
    public PageResult<LmsPlanDiscussionDO> getTopicPage(LmsPlanDiscussionPageReqVO pageReqVO, boolean portalMode, Long userId) {
        if (portalMode) {
            planUserService.validateActivePlanUser(pageReqVO.getPlanId(), userId);
            return discussionMapper.selectTopicPage(pageReqVO, LmsPlanDiscussionDO.PARENT_ID_TOPIC, false);
        }
        return discussionMapper.selectTopicPage(pageReqVO, LmsPlanDiscussionDO.PARENT_ID_TOPIC, pageReqVO.getHidden());
    }

    @Override
    public List<LmsPlanDiscussionDO> getReplyList(Long topicId, boolean portalMode, Long userId) {
        // 1. 校验是主题
        LmsPlanDiscussionDO topic = validateDiscussionExists(topicId);
        validateTopic(topic);

        // 2. 学员端，校验是计划的有效学员，且主题未隐藏；只返回未隐藏的回复
        if (portalMode) {
            planUserService.validateActivePlanUser(topic.getPlanId(), userId);
            validateTopicVisible(topic);
            return discussionMapper.selectReplyListByParentId(topicId, false);
        }
        return discussionMapper.selectReplyListByParentId(topicId, null);
    }

    @Override
    public List<Long> getMentionableMemberUserIds(Long planId, boolean portalMode, Long userId) {
        LmsPlanDO plan = validatePlanAccess(planId, portalMode, userId);
        List<Long> memberUserIds = getMemberUserIds(plan);
        return filterList(memberUserIds, memberUserId -> ObjUtil.notEqual(memberUserId, userId));
    }

}
