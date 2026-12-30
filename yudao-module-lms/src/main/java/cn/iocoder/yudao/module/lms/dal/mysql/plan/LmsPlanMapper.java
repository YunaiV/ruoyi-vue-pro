package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan.LmsPlanPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalPlanCatalogPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.plan.LmsPlanDO;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * LMS 培训计划 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsPlanMapper extends BaseMapperX<LmsPlanDO> {

    default PageResult<LmsPlanDO> selectPage(LmsPlanPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanDO>()
                .likeIfPresent(LmsPlanDO::getName, reqVO.getName())
                .eqIfPresent(LmsPlanDO::getStatus, reqVO.getStatus())
                .eqIfPresent(LmsPlanDO::getTrainMode, reqVO.getTrainMode())
                .eqIfPresent(LmsPlanDO::getJoinMode, reqVO.getJoinMode())
                .betweenIfPresent(LmsPlanDO::getStartTime, reqVO.getStartTime())
                .orderByDesc(LmsPlanDO::getId));
    }

    default PageResult<LmsPlanDO> selectPageByIdsAndEndTimeGe(LmsPortalPlanCatalogPageReqVO reqVO, Collection<Long> ids,
                                                             LocalDateTime endTime) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanDO>()
                .likeIfPresent(LmsPlanDO::getName, reqVO.getName())
                .in(LmsPlanDO::getId, ids)
                .ge(LmsPlanDO::getEndTime, endTime)
                .orderByAsc(LmsPlanDO::getStartTime)
                .orderByDesc(LmsPlanDO::getId));
    }

    default List<LmsPlanDO> selectListByStatusAndJoinModesAndEndTimeGe(Integer status, Collection<Integer> joinModes,
                                                                       LocalDateTime endTime) {
        return selectList(new LambdaQueryWrapperX<LmsPlanDO>()
                .eq(LmsPlanDO::getStatus, status)
                .in(LmsPlanDO::getJoinMode, joinModes)
                .ge(LmsPlanDO::getEndTime, endTime));
    }

    default List<LmsPlanDO> selectListByStatusAndEndTimeLe(Integer status, LocalDateTime endTime) {
        return selectList(new LambdaQueryWrapperX<LmsPlanDO>()
                .eq(LmsPlanDO::getStatus, status)
                .le(LmsPlanDO::getEndTime, endTime));
    }

    default List<LmsPlanDO> selectListByStatusAndRemindSentAndStartTimeBetween(Integer status, Boolean remindSent,
                                                                              LocalDateTime startTimeBegin,
                                                                              LocalDateTime startTimeEnd) {
        return selectList(new LambdaQueryWrapperX<LmsPlanDO>()
                .eq(LmsPlanDO::getStatus, status)
                .eq(LmsPlanDO::getRemindSent, remindSent)
                .between(LmsPlanDO::getStartTime, startTimeBegin, startTimeEnd));
    }

    default List<LmsPlanDO> selectListByStatus(Integer status) {
        return selectList(LmsPlanDO::getStatus, status);
    }

    default List<LmsPlanDO> selectListByAssistantUserId(Long userId) {
        return selectList(new LambdaQueryWrapperX<LmsPlanDO>()
                .findInSet(LmsPlanDO::getAssistantUserIds, userId));
    }

    default int updateByIdAndStatus(Long id, Integer status, LmsPlanDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanDO>()
                .eq(LmsPlanDO::getId, id).eq(LmsPlanDO::getStatus, status));
    }

    default int updateRemindSentByIdAndRemindSent(Long id, Boolean oldRemindSent, Boolean newRemindSent) {
        return update(new LmsPlanDO().setRemindSent(newRemindSent), new LambdaUpdateWrapper<LmsPlanDO>()
                .eq(LmsPlanDO::getId, id).eq(LmsPlanDO::getRemindSent, oldRemindSent));
    }

    /**
     * 更新培训计划，支持清空报名截止时间；计划状态已变化，或名额上限小于已入班人数时不更新
     *
     * @param updateObj 更新对象
     * @param status    更新前的状态
     * @return 更新的行数
     */
    default int updateForSave(LmsPlanDO updateObj, Integer status) {
        return update(updateObj, new LambdaUpdateWrapperX<LmsPlanDO>()
                .setNullIfAbsent(updateObj, LmsPlanDO::getEnrollEndTime)
                .eq(LmsPlanDO::getId, updateObj.getId())
                .eq(LmsPlanDO::getStatus, status)
                .apply("({0} = 0 OR enrolled_count <= {0})", updateObj.getMaxCount()));
    }

    /**
     * 更新计划的最新班务公告，支持清空公告发布时间
     *
     * @param id         计划编号
     * @param notice     公告内容
     * @param noticeTime 公告发布时间
     * @return 更新的行数
     */
    default int updateLatestNotice(Long id, String notice, LocalDateTime noticeTime) {
        LmsPlanDO updateObj = new LmsPlanDO().setNotice(notice).setNoticeTime(noticeTime);
        return update(updateObj, new LambdaUpdateWrapperX<LmsPlanDO>()
                .setNullIfAbsent(updateObj, LmsPlanDO::getNoticeTime)
                .eq(LmsPlanDO::getId, id));
    }

    default int deleteByIdAndStatus(Long id, Integer status) {
        return delete(new LambdaQueryWrapperX<LmsPlanDO>()
                .eq(LmsPlanDO::getId, id).eq(LmsPlanDO::getStatus, status));
    }

    /**
     * 占用名额；名额不足或计划不在进行中时不更新
     *
     * @param id    计划编号
     * @param count 占用人数
     * @return 更新的行数
     */
    default int updateEnrolledCountIncr(Long id, int count) {
        return update(null, new LambdaUpdateWrapper<LmsPlanDO>()
                .setIncrBy(LmsPlanDO::getEnrolledCount, count)
                .eq(LmsPlanDO::getId, id)
                .eq(LmsPlanDO::getStatus, LmsPlanStatusEnum.PUBLISHED.getStatus())
                .apply("(max_count = 0 OR enrolled_count + {0} <= max_count)", count));
    }

    default int updateEnrolledCountDecr(Long id, int count) {
        return update(null, new LambdaUpdateWrapper<LmsPlanDO>()
                .setDecrBy(LmsPlanDO::getEnrolledCount, count)
                .eq(LmsPlanDO::getId, id)
                .ge(LmsPlanDO::getEnrolledCount, count));
    }

    default Long selectCountByCategoryId(Long categoryId) {
        return selectCount(LmsPlanDO::getCategoryId, categoryId);
    }

    default Long selectCountByCertificateTemplateId(Long certificateTemplateId) {
        return selectCount(LmsPlanDO::getCertificateTemplateId, certificateTemplateId);
    }

}
