package cn.iocoder.yudao.module.lms.service.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.notice.LmsPlanNoticeSaveReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanNoticeDO;

/**
 * LMS 培训计划公告 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsPlanNoticeService {

    /**
     * 发布培训计划公告，并回写计划的最新班务公告；需要时向在训学员发送站内信
     *
     * @param createReqVO 发布信息
     * @param userId      发布人用户编号
     * @return 公告编号
     */
    Long createPlanNotice(LmsPlanNoticeSaveReqVO createReqVO, Long userId);

    /**
     * 修改培训计划公告，不会重新发送站内信
     *
     * @param updateReqVO 修改信息
     */
    void updatePlanNotice(LmsPlanNoticeSaveReqVO updateReqVO);

    /**
     * 置顶或取消置顶培训计划公告
     *
     * @param id  公告编号
     * @param top 是否置顶
     */
    void updatePlanNoticeTop(Long id, Boolean top);

    /**
     * 删除培训计划公告
     *
     * @param id 公告编号
     */
    void deletePlanNotice(Long id);

    /**
     * 查询培训计划公告分页，置顶的排在前面
     *
     * @param pageReqVO 分页查询
     * @return 公告分页
     */
    PageResult<LmsPlanNoticeDO> getPlanNoticePage(LmsPlanNoticePageReqVO pageReqVO);

    /**
     * 查询学员端的培训计划公告分页，并校验是计划的有效学员
     *
     * @param pageReqVO 分页查询
     * @param userId    学员用户编号
     * @return 公告分页
     */
    PageResult<LmsPlanNoticeDO> getPortalPlanNoticePage(LmsPlanNoticePageReqVO pageReqVO, Long userId);

}
