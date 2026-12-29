package cn.iocoder.yudao.module.lms.dal.mysql.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaUpdateWrapperX;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * LMS 课程答疑 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface LmsCourseQaMapper extends BaseMapperX<LmsCourseQaDO> {

    default PageResult<LmsCourseQaDO> selectPageByParentId(LmsTeachingQaPageReqVO reqVO, Long parentId, Collection<Long> courseIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getParentId, parentId)
                .eqIfPresent(LmsCourseQaDO::getCourseId, reqVO.getCourseId())
                .inIfPresent(LmsCourseQaDO::getCourseId, courseIds)
                .likeIfPresent(LmsCourseQaDO::getContent, reqVO.getContent())
                .eqIfPresent(LmsCourseQaDO::getReplied, reqVO.getReplied())
                .eqIfPresent(LmsCourseQaDO::getHidden, reqVO.getHidden())
                .orderByAsc(LmsCourseQaDO::getReplied)
                .orderByDesc(LmsCourseQaDO::getLastAskTime)
                .orderByDesc(LmsCourseQaDO::getId));
    }

    default PageResult<LmsCourseQaDO> selectPageByCourseIdAndParentId(LmsPortalQaPageReqVO reqVO, Long courseId, Long parentId) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getCourseId, courseId)
                .eq(LmsCourseQaDO::getParentId, parentId)
                .eq(LmsCourseQaDO::getHidden, false)
                .eqIfPresent(LmsCourseQaDO::getLessonId, reqVO.getLessonId())
                .orderByDesc(LmsCourseQaDO::getTop)
                .orderByDesc(LmsCourseQaDO::getLastAskTime)
                .orderByDesc(LmsCourseQaDO::getId));
    }

    default List<LmsCourseQaDO> selectListByParentIds(Collection<Long> parentIds) {
        return selectList(new LambdaQueryWrapperX<LmsCourseQaDO>()
                .in(LmsCourseQaDO::getParentId, parentIds)
                .orderByAsc(LmsCourseQaDO::getId));
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(LmsCourseQaDO::getCourseId, courseId);
    }

    default int updateReplyCountIncr(Long id, int incrCount) {
        LmsCourseQaDO updateObj = new LmsCourseQaDO().setReplied(true);
        return update(updateObj, new LambdaUpdateWrapper<LmsCourseQaDO>()
                .setIncrBy(LmsCourseQaDO::getReplyCount, incrCount)
                .eq(LmsCourseQaDO::getId, id));
    }

    default int deleteByIdAndReplyCount(Long id, Integer replyCount) {
        return delete(new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getId, id)
                .eq(LmsCourseQaDO::getReplyCount, replyCount));
    }

    default void updateHiddenById(Long id, Boolean hidden, Long hideUserId, LocalDateTime hideTime) {
        LmsCourseQaDO updateObj = new LmsCourseQaDO().setHidden(hidden).setTop(false)
                .setHideUserId(hideUserId).setHideTime(hideTime);
        update(updateObj, new LambdaUpdateWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getId, id)
                .setNullIfAbsent(updateObj, LmsCourseQaDO::getHideUserId, LmsCourseQaDO::getHideTime));
    }

}
