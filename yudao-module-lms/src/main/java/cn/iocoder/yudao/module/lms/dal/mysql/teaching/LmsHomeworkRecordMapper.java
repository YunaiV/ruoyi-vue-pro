package cn.iocoder.yudao.module.lms.dal.mysql.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import cn.iocoder.yudao.module.lms.enums.teaching.LmsHomeworkStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * LMS 作业提交记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsHomeworkRecordMapper extends BaseMapperX<LmsHomeworkRecordDO> {

    default PageResult<LmsHomeworkRecordDO> selectPage(LmsTeachingHomeworkPageReqVO reqVO, Collection<Long> courseIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsHomeworkRecordDO>()
                .eqIfPresent(LmsHomeworkRecordDO::getCourseId, reqVO.getCourseId())
                .inIfPresent(LmsHomeworkRecordDO::getCourseId, courseIds)
                .eqIfPresent(LmsHomeworkRecordDO::getStatus, reqVO.getStatus())
                .eqIfPresent(LmsHomeworkRecordDO::getLatest, reqVO.getLatest())
                .betweenIfPresent(LmsHomeworkRecordDO::getSubmitTime, reqVO.getSubmitTime())
                .ge(LmsHomeworkRecordDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE)
                .orderByAsc(LmsHomeworkRecordDO::getStatus)
                .orderByDesc(LmsHomeworkRecordDO::getSubmitTime)
                .orderByDesc(LmsHomeworkRecordDO::getId));
    }

    default List<LmsHomeworkRecordDO> selectListByLessonRecordId(Long lessonRecordId) {
        return selectList(new LambdaQueryWrapperX<LmsHomeworkRecordDO>()
                .eq(LmsHomeworkRecordDO::getLessonRecordId, lessonRecordId)
                .orderByDesc(LmsHomeworkRecordDO::getAttemptIndex));
    }

    default LmsHomeworkRecordDO selectByLessonRecordIdAndLatest(Long lessonRecordId) {
        return selectOne(LmsHomeworkRecordDO::getLessonRecordId, lessonRecordId, LmsHomeworkRecordDO::getLatest, true);
    }

    default int updateSubmitByIdAndLatestAndPending(Long id, LmsHomeworkRecordDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsHomeworkRecordDO>()
                .eq(LmsHomeworkRecordDO::getId, id)
                .eq(LmsHomeworkRecordDO::getLatest, true)
                .eq(LmsHomeworkRecordDO::getStatus, LmsHomeworkStatusEnum.PENDING.getStatus()));
    }

    default int updateGradeByIdAndLatestAndPending(Long id, LocalDateTime submitTime, LmsHomeworkRecordDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsHomeworkRecordDO>()
                .eq(LmsHomeworkRecordDO::getId, id)
                .eq(LmsHomeworkRecordDO::getLatest, true)
                .eq(LmsHomeworkRecordDO::getStatus, LmsHomeworkStatusEnum.PENDING.getStatus())
                .eq(submitTime != null, LmsHomeworkRecordDO::getSubmitTime, submitTime));
    }

    default int deleteListByLessonRecordIdsAndPlanId(Collection<Long> lessonRecordIds, Long planId) {
        return delete(new LambdaQueryWrapperX<LmsHomeworkRecordDO>()
                .in(LmsHomeworkRecordDO::getLessonRecordId, lessonRecordIds)
                .eq(LmsHomeworkRecordDO::getPlanId, planId));
    }

}
