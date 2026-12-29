package cn.iocoder.yudao.module.lms.dal.mysql.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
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

    default PageResult<LmsCourseQaDO> selectPageByCourseId(LmsPortalQaPageReqVO reqVO, Long courseId) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getCourseId, courseId)
                .eq(LmsCourseQaDO::getParentId, LmsCourseQaDO.PARENT_ID_ROOT)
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

    /**
     * 累加教学方回复数，同时更新为已答复
     *
     * @param id        编号
     * @param incrCount 增加的回复数
     * @return 更新的行数
     */
    default int updateReplyCountIncr(Long id, int incrCount) {
        return update(null, new LambdaUpdateWrapper<LmsCourseQaDO>()
                .setIncrBy(LmsCourseQaDO::getReplyCount, incrCount)
                .set(LmsCourseQaDO::getReplied, true)
                .eq(LmsCourseQaDO::getId, id));
    }

    /**
     * 删除指定回复数的提问；避免删除时，教学方刚好回复
     *
     * @param id         编号
     * @param replyCount 回复数
     * @return 删除的行数
     */
    default int deleteByIdAndReplyCount(Long id, Integer replyCount) {
        return delete(new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getId, id)
                .eq(LmsCourseQaDO::getReplyCount, replyCount));
    }

    /**
     * 更新隐藏状态，同时取消置顶
     *
     * @param id         编号
     * @param hidden     是否隐藏
     * @param hideUserId 隐藏操作人，恢复时为空
     * @param hideTime   隐藏时间，恢复时为空
     */
    default void updateHiddenById(Long id, Boolean hidden, Long hideUserId, LocalDateTime hideTime) {
        LmsCourseQaDO updateObj = new LmsCourseQaDO().setHidden(hidden).setTop(false);
        update(updateObj, new LambdaUpdateWrapper<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getId, id)
                .set(LmsCourseQaDO::getHideUserId, hideUserId)
                .set(LmsCourseQaDO::getHideTime, hideTime));
    }

}
