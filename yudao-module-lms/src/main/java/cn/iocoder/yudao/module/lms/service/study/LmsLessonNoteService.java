package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.note.LmsPortalNoteUpdateReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonNoteDO;

import java.util.List;

/**
 * LMS 课时学习笔记 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsLessonNoteService {

    /**
     * 查询本人在课程下的学习笔记列表
     *
     * @param userId   学员用户编号
     * @param courseId 课程编号
     * @param lessonId 课时编号，为空表示课程下全部课时
     * @return 学习笔记列表，按编号倒序
     */
    List<LmsLessonNoteDO> getLessonNoteList(Long userId, Long courseId, Long lessonId);

    /**
     * 新增学习笔记；只允许本人未退课的正式选课，不支持学员视角试学
     *
     * @param reqVO  笔记信息
     * @param userId 学员用户编号
     * @return 笔记编号
     */
    Long createLessonNote(LmsPortalNoteCreateReqVO reqVO, Long userId);

    /**
     * 修改本人的学习笔记内容与高亮颜色
     *
     * @param reqVO  笔记信息
     * @param userId 学员用户编号
     */
    void updateLessonNote(LmsPortalNoteUpdateReqVO reqVO, Long userId);

    /**
     * 删除本人的学习笔记
     *
     * @param id     笔记编号
     * @param userId 学员用户编号
     */
    void deleteLessonNote(Long id, Long userId);

}
