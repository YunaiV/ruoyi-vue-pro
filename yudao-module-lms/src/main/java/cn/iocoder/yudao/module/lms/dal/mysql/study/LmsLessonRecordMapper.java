package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.lesson.LmsLessonRecordPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * LMS 课时学习记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsLessonRecordMapper extends BaseMapperX<LmsLessonRecordDO> {

    default PageResult<LmsLessonRecordDO> selectPage(LmsLessonRecordPageReqVO reqVO, Collection<Long> userIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsLessonRecordDO>()
                .eqIfPresent(LmsLessonRecordDO::getCourseId, reqVO.getCourseId())
                .eqIfPresent(LmsLessonRecordDO::getLessonId, reqVO.getLessonId())
                .inIfPresent(LmsLessonRecordDO::getUserId, userIds)
                .eqIfPresent(LmsLessonRecordDO::getFinished, reqVO.getFinished())
                .betweenIfPresent(LmsLessonRecordDO::getFinishTime, reqVO.getFinishTime())
                .ge(LmsLessonRecordDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE) // 排除试学记录
                .orderByDesc(LmsLessonRecordDO::getLastHeartbeatTime)
                .orderByDesc(LmsLessonRecordDO::getId));
    }

    default List<LmsLessonRecordDO> selectListByEnrollmentId(Long enrollmentId) {
        return selectList(LmsLessonRecordDO::getEnrollmentId, enrollmentId);
    }

    default LmsLessonRecordDO selectByEnrollmentIdAndLessonId(Long enrollmentId, Long lessonId) {
        return selectOne(LmsLessonRecordDO::getEnrollmentId, enrollmentId, LmsLessonRecordDO::getLessonId, lessonId);
    }

    default Long selectCountByLessonId(Long lessonId) {
        return selectCount(new LambdaQueryWrapperX<LmsLessonRecordDO>()
                .eq(LmsLessonRecordDO::getLessonId, lessonId)
                .ge(LmsLessonRecordDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE));
    }

    default Long selectSumEffectiveDurationByCreateTime(LocalDateTime beginTime) {
        List<Map<String, Object>> rows = selectMaps(new QueryWrapper<LmsLessonRecordDO>()
                .select("SUM(effective_duration) AS total")
                .ge("plan_id", LmsEnrollmentDO.PLAN_ID_NONE)
                .ge("create_time", beginTime));
        Map<String, Object> result = CollUtil.getFirst(rows);
        return result == null ? 0L : MapUtil.getLong(result, "total", 0L);
    }

    /**
     * 查询学员在指定时间之后有学习心跳或完课的课时记录，不含试学
     *
     * @param userId    学员用户编号
     * @param beginTime 开始时间
     * @return 课时记录列表
     */
    default List<LmsLessonRecordDO> selectListByUserIdAndActiveTime(Long userId, LocalDateTime beginTime) {
        return selectList(new LambdaQueryWrapperX<LmsLessonRecordDO>()
                .eq(LmsLessonRecordDO::getUserId, userId)
                .ge(LmsLessonRecordDO::getPlanId, LmsEnrollmentDO.PLAN_ID_NONE)
                .and(wrapper -> wrapper.ge(LmsLessonRecordDO::getLastHeartbeatTime, beginTime)
                        .or().ge(LmsLessonRecordDO::getFinishTime, beginTime)));
    }

    default int deleteListByEnrollmentIdAndPlanId(Long enrollmentId, Long planId) {
        return delete(new LambdaQueryWrapperX<LmsLessonRecordDO>()
                .eq(LmsLessonRecordDO::getEnrollmentId, enrollmentId)
                .eq(LmsLessonRecordDO::getPlanId, planId));
    }

}
