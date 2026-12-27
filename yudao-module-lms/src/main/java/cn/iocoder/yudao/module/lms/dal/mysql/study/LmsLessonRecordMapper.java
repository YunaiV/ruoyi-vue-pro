package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * LMS 课时学习记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsLessonRecordMapper extends BaseMapperX<LmsLessonRecordDO> {

    default List<LmsLessonRecordDO> selectListByEnrollmentId(Long enrollmentId) {
        return selectList(LmsLessonRecordDO::getEnrollmentId, enrollmentId);
    }

    default LmsLessonRecordDO selectByEnrollmentIdAndLessonId(Long enrollmentId, Long lessonId) {
        return selectOne(LmsLessonRecordDO::getEnrollmentId, enrollmentId, LmsLessonRecordDO::getLessonId, lessonId);
    }

    default LmsLessonRecordDO selectByEnrollmentIdAndLessonIdForUpdate(Long enrollmentId, Long lessonId) {
        return selectOneForUpdate(LmsLessonRecordDO::getEnrollmentId, enrollmentId, LmsLessonRecordDO::getLessonId, lessonId);
    }

    /**
     * 查询学员在所有课时的最近有效心跳时间
     *
     * @param userId 学员用户编号
     * @return 最近有效心跳时间；没有心跳时返回 null
     */
    default LocalDateTime selectLastHeartbeatTimeByUserId(Long userId) {
        LmsLessonRecordDO record = selectFirstOne(new LambdaQueryWrapperX<LmsLessonRecordDO>()
                .eq(LmsLessonRecordDO::getUserId, userId)
                .isNotNull(LmsLessonRecordDO::getLastHeartbeatTime)
                .orderByDesc(LmsLessonRecordDO::getLastHeartbeatTime));
        return record == null ? null : record.getLastHeartbeatTime();
    }

    default Long selectCountByLessonId(Long lessonId) {
        return selectCount(LmsLessonRecordDO::getLessonId, lessonId);
    }

    default Long selectSumEffectiveDuration(LocalDateTime beginTime) {
        Map<String, Object> result = CollUtil.getFirst(selectMaps(new QueryWrapper<LmsLessonRecordDO>()
                .select("SUM(effective_duration) AS total")
                .ge("create_time", beginTime)));
        return result == null ? 0L : MapUtil.getLong(result, "total", 0L);
    }

}
