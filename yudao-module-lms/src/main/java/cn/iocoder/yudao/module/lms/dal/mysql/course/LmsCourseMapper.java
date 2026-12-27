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

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

/**
 * LMS 课程 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCourseMapper extends BaseMapperX<LmsCourseDO> {

    default PageResult<LmsCourseDO> selectPage(LmsCoursePageReqVO reqVO, Collection<Long> categoryIds, Long lecturerId) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseDO>()
                .likeIfPresent(LmsCourseDO::getName, reqVO.getName())
                .inIfPresent(LmsCourseDO::getCategoryId, categoryIds)
                .eqIfPresent(LmsCourseDO::getStatus, reqVO.getStatus())
                .eqIfPresent(LmsCourseDO::getDisableSelfLearning, reqVO.getDisableSelfLearning())
                .betweenIfPresent(LmsCourseDO::getCreateTime, reqVO.getCreateTime())
                // TODO @AI：是不是搞个 findInSet 的方法到 LambdaQueryWrapperX 里。然后后续 agents md 里可以加下用法；
                .apply(lecturerId != null, "(" + MyBatisUtils.findInSet("lecturer_ids") + ")", lecturerId)
                .orderByAsc(LmsCourseDO::getSort)
                .orderByDesc(LmsCourseDO::getId));
    }

    default PageResult<LmsCourseDO> selectCatalogPage(LmsPortalCoursePageReqVO reqVO, Collection<Long> categoryIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseDO>()
                .likeIfPresent(LmsCourseDO::getName, reqVO.getName())
                .inIfPresent(LmsCourseDO::getCategoryId, categoryIds)
                .eq(LmsCourseDO::getStatus, LmsCourseStatusEnum.PUBLISHED.getStatus())
                .eq(LmsCourseDO::getDisableSelfLearning, false)
                .orderByAsc(LmsCourseDO::getSort)
                .orderByDesc(LmsCourseDO::getId));
    }

    default LmsCourseDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsCourseDO::getId, id);
    }

    default int updateByIdAndStatus(Long id, Integer status, LmsCourseDO updateObj) {
        return update(updateObj, new LambdaUpdateWrapper<LmsCourseDO>()
                .eq(LmsCourseDO::getId, id).eq(LmsCourseDO::getStatus, status));
    }

    default Long selectCountByStatus(Integer status) {
        return selectCount(LmsCourseDO::getStatus, status);
    }

    default Long selectCountByCreateTimeAfter(LocalDateTime createTime) {
        return selectCount(new LambdaQueryWrapperX<LmsCourseDO>().ge(LmsCourseDO::getCreateTime, createTime));
    }

    default Long selectCountByCategoryId(Long categoryId) {
        return selectCount(LmsCourseDO::getCategoryId, categoryId);
    }

    default Long selectCountByCertificateTemplateId(Long certificateTemplateId) {
        return selectCount(LmsCourseDO::getCertificateTemplateId, certificateTemplateId);
    }

    default Long selectCountByLecturerId(Long lecturerId) {
        return selectCount(new LambdaQueryWrapperX<LmsCourseDO>()
                .apply("(" + MyBatisUtils.findInSet("lecturer_ids") + ")", lecturerId));
    }

    default List<LmsCourseDO> selectListByLecturerIds(Collection<Long> lecturerIds) {
        if (CollUtil.isEmpty(lecturerIds)) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<LmsCourseDO>()
                .apply("(" + MyBatisUtils.findInSet("lecturer_ids", lecturerIds) + ")", lecturerIds.toArray()));
    }

    default List<LmsCourseDO> selectListByNameLike(String name) {
        return selectList(new LambdaQueryWrapperX<LmsCourseDO>().like(LmsCourseDO::getName, name));
    }

}
