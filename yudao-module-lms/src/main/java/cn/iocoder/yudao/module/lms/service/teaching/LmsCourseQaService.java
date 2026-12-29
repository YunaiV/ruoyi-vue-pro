package cn.iocoder.yudao.module.lms.service.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.qa.LmsPortalQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsCourseQaRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaHideReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaReplyReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.qa.LmsTeachingQaTopReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsCourseQaDO;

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
     * @param userId      学员用户编号
     * @param createReqVO 提问信息
     * @return 答疑编号
     */
    Long createQuestion(Long userId, LmsPortalQaCreateReqVO createReqVO);

    /**
     * 学员删除本人尚未被回复的提问
     *
     * @param userId 学员用户编号
     * @param id     提问编号
     */
    void deleteQuestion(Long userId, Long id);

    /**
     * 查询学员端的答疑分页，不包含已隐藏的提问
     *
     * @param userId    学员用户编号
     * @param pageReqVO 分页查询
     * @return 提问分页
     */
    PageResult<LmsCourseQaDO> getPortalQaPage(Long userId, LmsPortalQaPageReqVO pageReqVO);

    /**
     * 查询教学端的答疑分页，默认只查询本人课程
     *
     * @param userId    用户编号
     * @param pageReqVO 分页查询
     * @return 提问分页
     */
    PageResult<LmsCourseQaDO> getTeachingQaPage(Long userId, LmsTeachingQaPageReqVO pageReqVO);

    /**
     * 拼接提问的回复、追问与发布人昵称
     *
     * @param questions 提问列表
     * @return 答疑列表，与提问的顺序一致
     */
    List<LmsCourseQaRespVO> buildQaList(List<LmsCourseQaDO> questions);

    /**
     * 教学方回复提问，提交后通知提问人
     *
     * @param userId     回复人用户编号
     * @param replyReqVO 回复信息
     * @return 回复编号
     */
    Long replyQuestion(Long userId, LmsTeachingQaReplyReqVO replyReqVO);

    /**
     * 设置提问是否置顶
     *
     * @param userId   操作人用户编号
     * @param topReqVO 置顶信息
     */
    void updateQuestionTop(Long userId, LmsTeachingQaTopReqVO topReqVO);

    /**
     * 隐藏或恢复提问
     *
     * @param userId    操作人用户编号
     * @param hideReqVO 隐藏信息
     */
    void hideQuestion(Long userId, LmsTeachingQaHideReqVO hideReqVO);

    /**
     * 查询课程的答疑数量，包含提问与回复
     *
     * @param courseId 课程编号
     * @return 答疑数量
     */
    Long getCourseQaCountByCourseId(Long courseId);

}
