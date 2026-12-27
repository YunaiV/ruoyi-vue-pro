package cn.iocoder.yudao.module.lms.dal.mysql.plan;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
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

    /**
     * 查询开放报名的培训计划分页
     *
     * @param reqVO   分页查询
     * @param planIds 报名范围内的计划编号
     * @param now     当前时间
     * @return 培训计划分页
     */
    // TODO @AI：“selctPageBy” 是不是更合理，agents md 强调下；
    default PageResult<LmsPlanDO> selectCatalogPage(LmsPortalPlanCatalogPageReqVO reqVO, Collection<Long> planIds, LocalDateTime now) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsPlanDO>()
                .likeIfPresent(LmsPlanDO::getName, reqVO.getName())
                .in(LmsPlanDO::getId, planIds)
                .ge(LmsPlanDO::getEndTime, now)
                .orderByAsc(LmsPlanDO::getStartTime)
                .orderByDesc(LmsPlanDO::getId));
    }

    default List<LmsPlanDO> selectListByStatusAndJoinModes(Integer status, Collection<Integer> joinModes, LocalDateTime now) {
        return selectList(new LambdaQueryWrapperX<LmsPlanDO>()
                .eq(LmsPlanDO::getStatus, status)
                .in(LmsPlanDO::getJoinMode, joinModes)
                .ge(LmsPlanDO::getEndTime, now));
    }

    default List<LmsPlanDO> selectListByStatus(Integer status) {
        return selectList(LmsPlanDO::getStatus, status);
    }

    default LmsPlanDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsPlanDO::getId, id);
    }

    default int updateByIdAndStatus(Long id, Integer status, LmsPlanDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsPlanDO>()
                .eq(LmsPlanDO::getId, id).eq(LmsPlanDO::getStatus, status));
    }

    /**
     * 更新培训计划；报名截止时间单独设置，支持置空
     *
     * @param updateObj     更新对象
     * @param enrollEndTime 报名截止时间，允许为空
     */
    default void updateByIdAndEnrollEndTime(LmsPlanDO updateObj, LocalDateTime enrollEndTime) {
        update(updateObj.setEnrollEndTime(null), new LambdaUpdateWrapper<LmsPlanDO>()
                .eq(LmsPlanDO::getId, updateObj.getId())
                .set(LmsPlanDO::getEnrollEndTime, enrollEndTime));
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

    /**
     * 释放名额
     *
     * @param id    计划编号
     * @param count 释放人数
     * @return 更新的行数
     */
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
