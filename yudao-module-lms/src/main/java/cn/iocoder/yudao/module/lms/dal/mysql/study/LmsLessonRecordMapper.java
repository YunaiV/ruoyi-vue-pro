package cn.iocoder.yudao.module.lms.dal.mysql.study;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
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

    default LmsLessonRecordDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsLessonRecordDO::getId, id);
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
