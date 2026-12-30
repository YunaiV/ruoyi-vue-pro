package cn.iocoder.yudao.module.lms.service.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.util.JdbcUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticeSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanNoticeDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanUserDO;
import cn.iocoder.yudao.module.lms.dal.mysql.plan.LmsPlanNoticeMapper;
import cn.iocoder.yudao.module.lms.enums.LmsNotifyTemplateConstants;
import cn.iocoder.yudao.module.system.api.notify.NotifyMessageSendApi;
import cn.iocoder.yudao.module.system.api.notify.dto.NotifySendSingleToUserReqDTO;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.lms.enums.ErrorCodeConstants.PLAN_NOTICE_NOT_EXISTS;

/**
 * LMS 培训计划公告 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
@Slf4j
public class LmsPlanNoticeServiceImpl implements LmsPlanNoticeService {

    /**
     * 站内信中公告内容的最大长度，超出部分截断，避免超过站内信内容的长度限制
     */
    private static final int NOTIFY_CONTENT_MAX_LENGTH = 200;

    @Resource
    private LmsPlanNoticeMapper planNoticeMapper;

    @Resource
    private LmsPlanService planService;
    @Resource
    private LmsPlanUserService planUserService;

    @Resource
    private NotifyMessageSendApi notifyMessageSendApi;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createPlanNotice(LmsPlanNoticeSaveReqVO createReqVO, Long userId) {
        // 1. 校验计划存在
        LmsPlanDO plan = planService.validatePlanExists(createReqVO.getPlanId());

        // 2. 插入公告
        LmsPlanNoticeDO notice = new LmsPlanNoticeDO().setPlanId(plan.getId())
                .setTitle(createReqVO.getTitle()).setContent(createReqVO.getContent())
                .setTop(ObjUtil.defaultIfNull(createReqVO.getTop(), Boolean.FALSE))
                .setSendNotify(ObjUtil.defaultIfNull(createReqVO.getSendNotify(), Boolean.FALSE))
                .setNotifyCount(0).setPublisherUserId(userId);
        planNoticeMapper.insert(notice);

        // 3.1 回写计划的最新班务公告，兼容单条公告的展示
        syncPlanLatestNotice(plan.getId());
        // 3.2 提交后，向在训学员发送站内信，避免长事务
        if (Boolean.TRUE.equals(notice.getSendNotify())) {
            JdbcUtils.executeAfterCommit(() -> sendNoticeMessages(plan, notice));
        }
        return notice.getId();
    }

    /**
     * 按最新一条公告，回写计划的最新班务公告与发布时间；没有公告时，清空计划的班务公告
     *
     * @param planId 计划编号
     */
    private void syncPlanLatestNotice(Long planId) {
        LmsPlanNoticeDO latestNotice = planNoticeMapper.selectLatestByPlanId(planId);
        if (latestNotice == null) {
            planService.updatePlanLatestNotice(planId, StrUtil.EMPTY, null);
            return;
        }
        planService.updatePlanLatestNotice(planId, buildPlanLatestNotice(latestNotice), latestNotice.getCreateTime());
    }

    /**
     * 拼接回写到计划的最新班务公告
     *
     * @param notice 公告
     * @return 最新班务公告
     */
    @VisibleForTesting
    static String buildPlanLatestNotice(LmsPlanNoticeDO notice) {
        return StrUtil.format("【{}】{}", notice.getTitle(), notice.getContent());
    }

    /**
     * 向在训学员逐个发送公告站内信，并记录发送成功人数；单个学员发送失败，不影响其他学员
     *
     * 在事务提交后执行，任何异常只记录日志，不影响发布结果
     *
     * @param plan   培训计划
     * @param notice 公告
     */
    private void sendNoticeMessages(LmsPlanDO plan, LmsPlanNoticeDO notice) {
        try {
            // 1. 查询在训学员
            List<LmsPlanUserDO> planUsers = planUserService.getTrainingPlanUserList(plan.getId());
            if (CollUtil.isEmpty(planUsers)) {
                return;
            }

            // 2. 逐个发送站内信
            Map<String, Object> templateParams = MapUtil.<String, Object>builder("planName", plan.getName())
                    .put("title", notice.getTitle())
                    .put("content", StrUtil.maxLength(notice.getContent(), NOTIFY_CONTENT_MAX_LENGTH)).build();
            int notifyCount = 0;
            for (LmsPlanUserDO planUser : planUsers) {
                if (sendNoticeMessage(notice, planUser.getUserId(), templateParams)) {
                    notifyCount++;
                }
            }

            // 3. 记录发送成功人数
            LmsPlanNoticeDO updateObj = new LmsPlanNoticeDO().setId(notice.getId()).setNotifyCount(notifyCount);
            planNoticeMapper.updateById(updateObj);
        } catch (Exception ex) {
            log.error("[sendNoticeMessages][计划({}) 公告({}) 发送公告站内信失败]", plan.getId(), notice.getId(), ex);
        }
    }

    /**
     * 向单个学员发送公告站内信
     *
     * @param notice         公告
     * @param userId         学员用户编号
     * @param templateParams 站内信模板参数
     * @return 是否发送成功
     */
    private boolean sendNoticeMessage(LmsPlanNoticeDO notice, Long userId, Map<String, Object> templateParams) {
        try {
            Long messageId = notifyMessageSendApi.sendSingleMessageToAdmin(new NotifySendSingleToUserReqDTO()
                    .setUserId(userId).setTemplateCode(LmsNotifyTemplateConstants.PLAN_NOTICE)
                    .setTemplateParams(templateParams));
            return messageId != null; // 模板停用时，不会发送，返回的编号为空
        } catch (Exception ex) {
            log.error("[sendNoticeMessage][公告({}) 学员({}) 发送公告站内信失败]", notice.getId(), userId, ex);
            return false;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updatePlanNotice(LmsPlanNoticeSaveReqVO updateReqVO) {
        // 1. 校验存在，且属于该计划
        LmsPlanNoticeDO notice = validatePlanNoticeExists(updateReqVO.getId());
        if (ObjUtil.notEqual(notice.getPlanId(), updateReqVO.getPlanId())) {
            throw exception(PLAN_NOTICE_NOT_EXISTS);
        }

        // 2. 更新公告；不重新发送站内信
        LmsPlanNoticeDO updateObj = new LmsPlanNoticeDO().setId(notice.getId())
                .setTitle(updateReqVO.getTitle()).setContent(updateReqVO.getContent()).setTop(updateReqVO.getTop());
        planNoticeMapper.updateById(updateObj);

        // 3. 回写计划的最新班务公告
        syncPlanLatestNotice(notice.getPlanId());
    }

    @Override
    public void updatePlanNoticeTop(Long id, Boolean top) {
        // 1. 校验存在
        validatePlanNoticeExists(id);

        // 2. 更新置顶
        LmsPlanNoticeDO updateObj = new LmsPlanNoticeDO().setId(id).setTop(top);
        planNoticeMapper.updateById(updateObj);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePlanNotice(Long id) {
        // 1. 校验存在
        LmsPlanNoticeDO notice = validatePlanNoticeExists(id);

        // 2. 删除公告
        planNoticeMapper.deleteById(id);

        // 3. 回写计划的最新班务公告；删除最后一条公告时清空
        syncPlanLatestNotice(notice.getPlanId());
    }

    @VisibleForTesting
    LmsPlanNoticeDO validatePlanNoticeExists(Long id) {
        LmsPlanNoticeDO notice = planNoticeMapper.selectById(id);
        if (notice == null) {
            throw exception(PLAN_NOTICE_NOT_EXISTS);
        }
        return notice;
    }

    @Override
    public PageResult<LmsPlanNoticeDO> getPlanNoticePage(LmsPlanNoticePageReqVO pageReqVO) {
        return planNoticeMapper.selectPage(pageReqVO);
    }

    @Override
    public PageResult<LmsPlanNoticeDO> getPortalPlanNoticePage(LmsPlanNoticePageReqVO pageReqVO, Long userId) {
        planUserService.validateActivePlanUser(pageReqVO.getPlanId(), userId);
        return planNoticeMapper.selectPage(pageReqVO);
    }

}
