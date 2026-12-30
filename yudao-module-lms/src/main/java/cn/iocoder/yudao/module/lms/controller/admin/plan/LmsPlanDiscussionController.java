package cn.iocoder.yudao.module.lms.controller.admin.plan;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionMemberRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionUpdateHiddenReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionUpdateTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDiscussionDO;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanDiscussionService;
import cn.iocoder.yudao.module.lms.service.plan.LmsPlanService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSetByFlatMap;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - LMS 培训计划讨论")
@RestController
@RequestMapping("/lms/plan/discussion")
@Validated
public class LmsPlanDiscussionController {

    /**
     * 成员角色名称 - 负责人
     */
    private static final String ROLE_LABEL_OWNER = "负责人";
    /**
     * 成员角色名称 - 协作者/助教
     */
    private static final String ROLE_LABEL_ASSISTANT = "助教";
    /**
     * 成员角色名称 - 学员
     */
    private static final String ROLE_LABEL_STUDENT = "学员";

    @Resource
    private LmsPlanDiscussionService discussionService;
    @Resource
    private LmsPlanService planService;

    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/page")
    @Operation(summary = "查询讨论主题分页")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<PageResult<LmsPlanDiscussionRespVO>> getDiscussionPage(@Valid LmsPlanDiscussionPageReqVO pageReqVO) {
        PageResult<LmsPlanDiscussionDO> pageResult = discussionService.getTopicPage(pageReqVO, false, getLoginUserId());
        return success(new PageResult<>(buildDiscussionList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/reply-list")
    @Operation(summary = "查询讨论主题的回复列表")
    @Parameter(name = "topicId", description = "讨论主题编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<List<LmsPlanDiscussionRespVO>> getDiscussionReplyList(@RequestParam("topicId") Long topicId) {
        List<LmsPlanDiscussionDO> list = discussionService.getReplyList(topicId, false, getLoginUserId());
        return success(buildDiscussionList(list));
    }

    @GetMapping("/member-list")
    @Operation(summary = "查询可提及的计划成员列表")
    @Parameter(name = "planId", description = "计划编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:query')")
    public CommonResult<List<LmsPlanDiscussionMemberRespVO>> getDiscussionMemberList(@RequestParam("planId") Long planId) {
        List<Long> userIds = discussionService.getMentionableMemberUserIds(planId, false, getLoginUserId());
        return success(buildMemberList(planId, userIds));
    }

    @PostMapping("/create")
    @Operation(summary = "发布讨论主题或回复")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Long> createDiscussion(@Valid @RequestBody LmsPlanDiscussionCreateReqVO createReqVO) {
        return success(discussionService.createDiscussion(createReqVO, false, getLoginUserId()));
    }

    @PutMapping("/update-top")
    @Operation(summary = "置顶或取消置顶讨论主题")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> updateDiscussionTop(@Valid @RequestBody LmsPlanDiscussionUpdateTopReqVO updateReqVO) {
        discussionService.updateDiscussionTop(updateReqVO.getId(), updateReqVO.getTop());
        return success(true);
    }

    @PutMapping("/update-hidden")
    @Operation(summary = "隐藏或恢复讨论")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> updateDiscussionHidden(@Valid @RequestBody LmsPlanDiscussionUpdateHiddenReqVO updateReqVO) {
        discussionService.updateDiscussionHidden(updateReqVO.getId(), updateReqVO.getHidden());
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除讨论", description = "删除主题时，一并删除其下的回复")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('lms:plan:update')")
    public CommonResult<Boolean> deleteDiscussion(@RequestParam("id") Long id) {
        discussionService.deleteDiscussion(id, false, getLoginUserId());
        return success(true);
    }

    // ========== VO 拼装 ==========

    private List<LmsPlanDiscussionRespVO> buildDiscussionList(List<LmsPlanDiscussionDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        // 1. 查询发布人与提及的用户
        Set<Long> userIds = convertSet(list, LmsPlanDiscussionDO::getUserId);
        userIds.addAll(convertSetByFlatMap(list, discussion -> CollUtil.emptyIfNull(discussion.getMentionUserIds()).stream()));
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        // 2. 拼接数据
        return BeanUtils.toBean(list, LmsPlanDiscussionRespVO.class, respVO -> {
            MapUtils.findAndThen(userMap, respVO.getUserId(), user -> respVO.setNickname(user.getNickname())
                    .setAvatar(user.getAvatar()));
            respVO.setMentionUserNicknames(convertList(respVO.getMentionUserIds(), mentionUserId -> {
                AdminUserRespDTO user = userMap.get(mentionUserId);
                return user != null ? user.getNickname() : "";
            }));
        });
    }

    private List<LmsPlanDiscussionMemberRespVO> buildMemberList(Long planId, List<Long> userIds) {
        if (CollUtil.isEmpty(userIds)) {
            return Collections.emptyList();
        }
        // 1. 查询计划与用户
        LmsPlanDO plan = planService.getPlan(planId);
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(userIds);
        // 2. 拼接数据
        return convertList(userIds, userId -> {
            LmsPlanDiscussionMemberRespVO memberVO = new LmsPlanDiscussionMemberRespVO().setUserId(userId)
                    .setRoleLabel(getMemberRoleLabel(plan, userId));
            MapUtils.findAndThen(userMap, userId, user -> memberVO.setNickname(user.getNickname()));
            return memberVO;
        });
    }

    private static String getMemberRoleLabel(LmsPlanDO plan, Long userId) {
        if (ObjUtil.equal(plan.getOwnerUserId(), userId)) {
            return ROLE_LABEL_OWNER;
        }
        if (CollUtil.contains(plan.getAssistantUserIds(), userId)) {
            return ROLE_LABEL_ASSISTANT;
        }
        return ROLE_LABEL_STUDENT;
    }

}
