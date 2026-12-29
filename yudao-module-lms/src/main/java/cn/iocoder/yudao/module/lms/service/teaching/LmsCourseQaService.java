package cn.iocoder.yudao.module.lms.service.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaHideReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaReplyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;

import java.util.Collection;
import java.util.List;

/**
 * LMS 课程答疑 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCourseQaService {

    /**
     * 学员提问，或对本人提问追问
     *
     * @param createReqVO 提问信息
     * @param userId      学员用户编号
     * @return 答疑编号
     */
    Long createQuestion(LmsPortalQaCreateReqVO createReqVO, Long userId);

    /**
     * 学员删除本人尚未被回复的提问
     *
     * @param id     提问编号
     * @param userId 学员用户编号
     */
    void deleteQuestion(Long id, Long userId);

    /**
     * 查询学员端的答疑分页，不包含已隐藏的提问
     *
     * @param pageReqVO 分页查询
     * @param userId    学员用户编号
     * @return 提问分页
     */
    PageResult<LmsCourseQaDO> getPortalQaPage(LmsPortalQaPageReqVO pageReqVO, Long userId);

    /**
     * 查询教学端的答疑分页，默认只查询本人课程
     *
     * @param pageReqVO 分页查询
     * @param userId    用户编号
     * @return 提问分页
     */
    PageResult<LmsCourseQaDO> getTeachingQaPage(LmsTeachingQaPageReqVO pageReqVO, Long userId);

    /**
     * 查询提问下的回复与追问列表
     *
     * @param parentIds 提问编号列表
     * @return 回复与追问列表，按发布时间升序
     */
    List<LmsCourseQaDO> getQaListByParentIds(Collection<Long> parentIds);

    /**
     * 教学方回复提问，提交后通知提问人
     *
     * @param replyReqVO 回复信息
     * @param userId     回复人用户编号
     * @return 回复编号
     */
    Long replyQuestion(LmsTeachingQaReplyReqVO replyReqVO, Long userId);

    /**
     * 设置提问是否置顶
     *
     * @param topReqVO 置顶信息
     * @param userId   操作人用户编号
     */
    void updateQuestionTop(LmsTeachingQaTopReqVO topReqVO, Long userId);

    /**
     * 设置提问是否隐藏；隐藏或恢复时，都会取消置顶
     *
     * @param hideReqVO 隐藏信息
     * @param userId    操作人用户编号
     */
    void updateQuestionHidden(LmsTeachingQaHideReqVO hideReqVO, Long userId);

    /**
     * 查询课程的答疑数量，包含提问与回复
     *
     * @param courseId 课程编号
     * @return 答疑数量
     */
    Long getCourseQaCountByCourseId(Long courseId);

}
