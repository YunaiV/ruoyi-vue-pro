package cn.iocoder.yudao.module.lms.dal.mysql.course;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.course.vo.course.LmsCoursePageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog.LmsPortalCoursePageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

/**
 * LMS 课程 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCourseMapper extends BaseMapperX<LmsCourseDO> {

    default PageResult<LmsCourseDO> selectPage(LmsCoursePageReqVO reqVO, Collection<Long> categoryIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseDO>()
                .likeIfPresent(LmsCourseDO::getName, reqVO.getName())
                .inIfPresent(LmsCourseDO::getCategoryId, categoryIds)
                .eqIfPresent(LmsCourseDO::getStatus, reqVO.getStatus())
                .eqIfPresent(LmsCourseDO::getDisableSelfLearning, reqVO.getDisableSelfLearning())
                .betweenIfPresent(LmsCourseDO::getCreateTime, reqVO.getCreateTime())
                .findInSetIfPresent(LmsCourseDO::getLecturerIds, reqVO.getLecturerId())
                .orderByAsc(LmsCourseDO::getSort)
                .orderByDesc(LmsCourseDO::getId));
    }

    default PageResult<LmsCourseDO> selectPageByPublishedAndSelfLearning(LmsPortalCoursePageReqVO reqVO, Collection<Long> categoryIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseDO>()
                .likeIfPresent(LmsCourseDO::getName, reqVO.getName())
                .inIfPresent(LmsCourseDO::getCategoryId, categoryIds)
                .eq(LmsCourseDO::getStatus, LmsCourseStatusEnum.PUBLISHED.getStatus())
                .eq(LmsCourseDO::getDisableSelfLearning, false)
                .findInSetIfPresent(LmsCourseDO::getLecturerIds, reqVO.getLecturerId())
                .orderByAsc(LmsCourseDO::getSort)
                .orderByDesc(LmsCourseDO::getId));
    }

    default int updateByIdAndStatus(Long id, Integer status, LmsCourseDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsCourseDO>()
                .eq(LmsCourseDO::getId, id).eq(LmsCourseDO::getStatus, status));
    }

    default int updateLessonCountIncr(Long id, int count) {
        return update(null, new LambdaUpdateWrapper<LmsCourseDO>()
                .setIncrBy(LmsCourseDO::getLessonCount, count)
                .eq(LmsCourseDO::getId, id));
    }

    default int updateLessonCountDecr(Long id, int count) {
        return update(null, new LambdaUpdateWrapper<LmsCourseDO>()
                .setDecrBy(LmsCourseDO::getLessonCount, count)
                .eq(LmsCourseDO::getId, id).ge(LmsCourseDO::getLessonCount, count)); // 避免减为负数
    }

    default int deleteByIdAndStatus(Long id, Integer status) {
        return delete(new LambdaQueryWrapperX<LmsCourseDO>()
                .eq(LmsCourseDO::getId, id).eq(LmsCourseDO::getStatus, status));
    }

    default Long selectCountByStatus(Integer status) {
        return selectCount(LmsCourseDO::getStatus, status);
    }

    default Long selectCountByCategoryId(Long categoryId) {
        return selectCount(LmsCourseDO::getCategoryId, categoryId);
    }

    default Long selectCountByCertificateTemplateId(Long certificateTemplateId) {
        return selectCount(LmsCourseDO::getCertificateTemplateId, certificateTemplateId);
    }

    default Long selectCountByLecturerId(Long lecturerId) {
        return selectCount(new LambdaQueryWrapperX<LmsCourseDO>()
                .findInSet(LmsCourseDO::getLecturerIds, lecturerId));
    }

    default List<LmsCourseDO> selectListByLecturerIds(Collection<Long> lecturerIds) {
        return selectList(new LambdaQueryWrapperX<LmsCourseDO>()
                .findInSet(LmsCourseDO::getLecturerIds, lecturerIds));
    }

    default List<LmsCourseDO> selectListByPublishedAndSelfLearningAndLecturerIds(Collection<Long> lecturerIds) {
        return selectList(new LambdaQueryWrapperX<LmsCourseDO>()
                .eq(LmsCourseDO::getStatus, LmsCourseStatusEnum.PUBLISHED.getStatus())
                .eq(LmsCourseDO::getDisableSelfLearning, false)
                .findInSet(LmsCourseDO::getLecturerIds, lecturerIds));
    }

    default List<LmsCourseDO> selectListByNameLike(String name) {
        return selectList(new LambdaQueryWrapperX<LmsCourseDO>().like(LmsCourseDO::getName, name));
    }

}
