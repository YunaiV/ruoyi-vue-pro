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

    /**
     * 查询学员答疑分页，只包含顶层提问
     *
     * @param reqVO     分页查询
     * @param courseIds 课程编号，为空表示全部
     * @return 提问分页
     */
    // TODO @AI：selectPageByXX？注释不用写？为什么“只包含顶层提问”，怎么体现出来了；
    default PageResult<LmsCourseQaDO> selectPage(LmsTeachingQaPageReqVO reqVO, Collection<Long> courseIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getParentId, LmsCourseQaDO.PARENT_ID_ROOT)
                .eqIfPresent(LmsCourseQaDO::getCourseId, reqVO.getCourseId())
                .inIfPresent(LmsCourseQaDO::getCourseId, courseIds)
                .likeIfPresent(LmsCourseQaDO::getContent, reqVO.getContent())
                .eqIfPresent(LmsCourseQaDO::getReplied, reqVO.getReplied())
                .eqIfPresent(LmsCourseQaDO::getHidden, reqVO.getHidden())
                .orderByAsc(LmsCourseQaDO::getReplied)
                .orderByDesc(LmsCourseQaDO::getLastAskTime)
                .orderByDesc(LmsCourseQaDO::getId));
    }

    // TODO @AI：selectPageBy？agents md 强调下；
    default PageResult<LmsCourseQaDO> selectPortalPage(LmsPortalQaPageReqVO reqVO, Long courseId) {
        return selectPage(reqVO, new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getCourseId, courseId)
                .eq(LmsCourseQaDO::getParentId, LmsCourseQaDO.PARENT_ID_ROOT)
                .eq(LmsCourseQaDO::getHidden, false)
                .eqIfPresent(LmsCourseQaDO::getLessonId, reqVO.getLessonId())
                .orderByDesc(LmsCourseQaDO::getTop)
                .orderByDesc(LmsCourseQaDO::getLastAskTime)
                .orderByDesc(LmsCourseQaDO::getId));
    }

    default List<LmsCourseQaDO> selectListByParentIds(Collection<Long> parentIds, Boolean hidden) {
        return selectList(new LambdaQueryWrapperX<LmsCourseQaDO>()
                .in(LmsCourseQaDO::getParentId, parentIds)
                .eqIfPresent(LmsCourseQaDO::getHidden, hidden)
                .orderByAsc(LmsCourseQaDO::getId));
    }

    default LmsCourseQaDO selectByIdForUpdate(Long id) {
        return selectOneForUpdate(LmsCourseQaDO::getId, id);
    }

    default Long selectCountByCourseId(Long courseId) {
        return selectCount(LmsCourseQaDO::getCourseId, courseId);
    }

    /**
     * 更新隐藏状态，同时取消置顶
     *
     * @param id         编号
     * @param hidden     是否隐藏
     * @param hideReason 隐藏原因
     * @param hideUserId 隐藏操作人，恢复时为空
     * @param hideTime   隐藏时间，恢复时为空
     */
    default void updateHiddenById(Long id, Boolean hidden, String hideReason, Long hideUserId, LocalDateTime hideTime) {
        update(new LmsCourseQaDO().setHidden(hidden).setHideReason(hideReason).setTop(false), new LambdaUpdateWrapper<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getId, id)
                .set(LmsCourseQaDO::getHideUserId, hideUserId)
                .set(LmsCourseQaDO::getHideTime, hideTime));
    }

    // TODO @AI：ByPending？agents md 。。。
    default Long selectCountPending() {
        return selectCount(new LambdaQueryWrapperX<LmsCourseQaDO>()
                .eq(LmsCourseQaDO::getParentId, LmsCourseQaDO.PARENT_ID_ROOT)
                .eq(LmsCourseQaDO::getReplied, false)
                .eq(LmsCourseQaDO::getHidden, false));
    }

}
