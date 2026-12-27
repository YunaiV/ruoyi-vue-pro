package cn.iocoder.yudao.module.lms.dal.mysql.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import cn.iocoder.yudao.module.lms.enums.teaching.LmsHomeworkStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * LMS 作业提交记录 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsHomeworkRecordMapper extends BaseMapperX<LmsHomeworkRecordDO> {

    /**
     * 查询作业批改分页
     *
     * @param reqVO     分页查询
     * @param courseIds 课程编号，为空表示全部
     * @return 作业分页
     */
    // TODO@AI：是不是不用写注释“查询作业批改分页”
    default PageResult<LmsHomeworkRecordDO> selectPage(LmsTeachingHomeworkPageReqVO reqVO, Collection<Long> courseIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsHomeworkRecordDO>()
                .eqIfPresent(LmsHomeworkRecordDO::getCourseId, reqVO.getCourseId())
                .inIfPresent(LmsHomeworkRecordDO::getCourseId, courseIds)
                .eqIfPresent(LmsHomeworkRecordDO::getStatus, reqVO.getStatus())
                .eq(!Boolean.FALSE.equals(reqVO.getLatest()), LmsHomeworkRecordDO::getLatest, true)
                .betweenIfPresent(LmsHomeworkRecordDO::getSubmitTime, reqVO.getSubmitTime())
                .orderByAsc(LmsHomeworkRecordDO::getStatus)
                .orderByDesc(LmsHomeworkRecordDO::getSubmitTime)
                .orderByDesc(LmsHomeworkRecordDO::getId));
    }

    default List<LmsHomeworkRecordDO> selectListByLessonRecordId(Long lessonRecordId) {
        return selectList(new LambdaQueryWrapperX<LmsHomeworkRecordDO>()
                .eq(LmsHomeworkRecordDO::getLessonRecordId, lessonRecordId)
                .orderByDesc(LmsHomeworkRecordDO::getAttemptIndex));
    }

    default LmsHomeworkRecordDO selectLatestByLessonRecordId(Long lessonRecordId) {
        return selectFirstOne(LmsHomeworkRecordDO::getLessonRecordId, lessonRecordId, LmsHomeworkRecordDO::getLatest, true);
    }

    default LmsHomeworkRecordDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsHomeworkRecordDO::getId, id);
    }

    /**
     * 批改作业；只有最新一轮且待批改时更新
     *
     * @param id        作业记录编号
     * @param updateObj 更新对象
     * @return 更新的行数
     */
    default int updateGradeById(Long id, LmsHomeworkRecordDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsHomeworkRecordDO>()
                .eq(LmsHomeworkRecordDO::getId, id)
                .eq(LmsHomeworkRecordDO::getLatest, true)
                .eq(LmsHomeworkRecordDO::getStatus, LmsHomeworkStatusEnum.PENDING.getStatus()));
    }

    // TODO @AI：看看“selectCountPending”命名；
    default Long selectCountPending() {
        return selectCount(LmsHomeworkRecordDO::getStatus, LmsHomeworkStatusEnum.PENDING.getStatus());
    }

}
