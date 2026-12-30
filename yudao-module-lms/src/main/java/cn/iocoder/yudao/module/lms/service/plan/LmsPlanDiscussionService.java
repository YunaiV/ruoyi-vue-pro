package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.discussion.LmsPlanDiscussionPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDiscussionDO;

import java.util.List;

/**
 * LMS 培训计划讨论 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsPlanDiscussionService {

    /**
     * 发布讨论主题或回复，并通知提及的计划成员
     *
     * @param createReqVO 发布信息
     * @param portalMode  是否学员端；学员端需要是计划的有效学员
     * @param userId      发布人用户编号
     * @return 讨论编号
     */
    Long createDiscussion(LmsPlanDiscussionCreateReqVO createReqVO, boolean portalMode, Long userId);

    /**
     * 置顶或取消置顶讨论主题；已隐藏的主题不允许置顶
     *
     * @param id  讨论主题编号
     * @param top 是否置顶
     */
    void updateDiscussionTop(Long id, Boolean top);

    /**
     * 隐藏或恢复讨论；回复的隐藏状态变化时，刷新主题的回复数与最近回复时间
     *
     * @param id     讨论编号
     * @param hidden 是否隐藏
     */
    void updateDiscussionHidden(Long id, Boolean hidden);

    /**
     * 删除讨论；删除主题时，一并删除其下的回复
     *
     * @param id         讨论编号
     * @param portalMode 是否学员端；学员端需要是计划的有效学员，且只能删除本人发布、未被隐藏的讨论
     * @param userId     操作人用户编号
     */
    void deleteDiscussion(Long id, boolean portalMode, Long userId);

    /**
     * 查询讨论主题分页，置顶的排在前面，再按最近回复时间倒序
     *
     * @param pageReqVO  分页查询
     * @param portalMode 是否学员端；学员端需要是计划的有效学员，且只返回未隐藏的主题
     * @param userId     操作人用户编号
     * @return 讨论主题分页
     */
    PageResult<LmsPlanDiscussionDO> getTopicPage(LmsPlanDiscussionPageReqVO pageReqVO, boolean portalMode, Long userId);

    /**
     * 查询讨论主题的回复列表，按发布时间正序
     *
     * @param topicId    讨论主题编号
     * @param portalMode 是否学员端；学员端需要是计划的有效学员，主题未隐藏，且只返回未隐藏的回复
     * @param userId     操作人用户编号
     * @return 回复列表
     */
    List<LmsPlanDiscussionDO> getReplyList(Long topicId, boolean portalMode, Long userId);

    /**
     * 查询计划可提及的成员用户编号列表：负责人、协作者/助教与有效学员，已去重，且不包含操作人本人
     *
     * @param planId     计划编号
     * @param portalMode 是否学员端；学员端需要是计划的有效学员
     * @param userId     操作人用户编号
     * @return 用户编号列表
     */
    List<Long> getMentionableMemberUserIds(Long planId, boolean portalMode, Long userId);

}
