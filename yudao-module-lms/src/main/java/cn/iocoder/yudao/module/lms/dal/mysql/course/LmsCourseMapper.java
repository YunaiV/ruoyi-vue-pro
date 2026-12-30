package cn.iocoder.yudao.module.lms.dal.mysql.course;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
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
                .findInSetIfPresent(LmsCourseDO::getCategoryIds, categoryIds)
                .eqIfPresent(LmsCourseDO::getStatus, reqVO.getStatus())
                .eqIfPresent(LmsCourseDO::getDisableSelfLearning, reqVO.getDisableSelfLearning())
                .betweenIfPresent(LmsCourseDO::getCreateTime, reqVO.getCreateTime())
                .findInSetIfPresent(LmsCourseDO::getLecturerIds, reqVO.getLecturerId())
                .orderByAsc(LmsCourseDO::getSort)
                .orderByDesc(LmsCourseDO::getId));
    }

    default PageResult<LmsCourseDO> selectPageByPublishedAndSelfLearning(LmsPortalCoursePageReqVO reqVO, Collection<Long> categoryIds,
                                                                         Collection<Long> userDeptIds) {
        LambdaQueryWrapperX<LmsCourseDO> query = new LambdaQueryWrapperX<LmsCourseDO>()
                .likeIfPresent(LmsCourseDO::getName, reqVO.getName())
                .findInSetIfPresent(LmsCourseDO::getCategoryIds, categoryIds)
                .eq(LmsCourseDO::getStatus, LmsCourseStatusEnum.PUBLISHED.getStatus())
                .eq(LmsCourseDO::getDisableSelfLearning, false)
                .findInSetIfPresent(LmsCourseDO::getLecturerIds, reqVO.getLecturerId());
        appendDeptVisibleCondition(query, userDeptIds);
        query.orderByAsc(LmsCourseDO::getSort).orderByDesc(LmsCourseDO::getId);
        return selectPage(reqVO, query);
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
        return selectCount(new LambdaQueryWrapperX<LmsCourseDO>()
                .findInSet(LmsCourseDO::getCategoryIds, categoryId));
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

    default List<LmsCourseDO> selectListByPublishedAndSelfLearningAndLecturerIds(Collection<Long> lecturerIds,
                                                                                Collection<Long> userDeptIds) {
        LambdaQueryWrapperX<LmsCourseDO> query = new LambdaQueryWrapperX<LmsCourseDO>()
                .eq(LmsCourseDO::getStatus, LmsCourseStatusEnum.PUBLISHED.getStatus())
                .eq(LmsCourseDO::getDisableSelfLearning, false)
                .findInSet(LmsCourseDO::getLecturerIds, lecturerIds);
        appendDeptVisibleCondition(query, userDeptIds);
        return selectList(query);
    }

    default List<LmsCourseDO> selectListByNameLike(String name) {
        return selectList(new LambdaQueryWrapperX<LmsCourseDO>().like(LmsCourseDO::getName, name));
    }

    /**
     * 添加可见部门的查询条件：未设置可见部门的课程全员可见，否则可见部门需包含用户所在部门或其上级部门
     *
     * @param query       查询条件
     * @param userDeptIds 用户所在部门及其全部上级部门的编号
     */
    static void appendDeptVisibleCondition(LambdaQueryWrapperX<LmsCourseDO> query, Collection<Long> userDeptIds) {
        // 直接拼接 SQL，避免空字符串经过 LongListTypeHandler 转换
        if (CollUtil.isEmpty(userDeptIds)) {
            query.apply("dept_ids = ''");
            return;
        }
        query.apply("(dept_ids = '' OR " + MyBatisUtils.findInSet("dept_ids", userDeptIds) + ")", userDeptIds.toArray());
    }

}
