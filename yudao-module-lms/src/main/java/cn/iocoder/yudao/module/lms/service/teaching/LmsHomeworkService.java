package cn.iocoder.yudao.module.lms.service.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkApproveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkRejectReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import cn.iocoder.yudao.module.lms.service.teaching.bo.LmsMyHomeworkRespBO;

import java.util.Collection;
import java.util.List;

/**
 * LMS 作业 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsHomeworkService {

    /**
     * 学员提交作业：首次提交或退回后重交时新增一轮；待批改时原地改答；提交即完课的作业提交后置课时完成
     *
     * @param submitReqVO 提交信息
     * @param userId      学员用户编号
     * @return 作业记录编号
     */
    Long submitHomework(LmsPortalHomeworkSubmitReqVO submitReqVO, Long userId);

    /**
     * 查询学员本人的课时作业
     *
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     * @param userId       学员用户编号
     * @return 学员作业
     */
    LmsMyHomeworkRespBO getMyHomework(Long enrollmentId, Long lessonId, Long userId);

    /**
     * 查询作业批改分页，默认只查询本人课程
     *
     * @param pageReqVO 分页查询
     * @param userId    用户编号
     * @return 作业分页
     */
    PageResult<LmsHomeworkRecordDO> getHomeworkPage(LmsTeachingHomeworkPageReqVO pageReqVO, Long userId);

    /**
     * 查询作业，校验课程归属；学员视角试学的作业按不存在处理
     *
     * @param id     作业记录编号
     * @param userId 用户编号
     * @return 作业记录
     */
    LmsHomeworkRecordDO getHomework(Long id, Long userId);

    /**
     * 查询课时学习记录的全部提交轮次
     *
     * @param lessonRecordId 课时学习记录编号
     * @return 作业记录列表，按轮次倒序
     */
    List<LmsHomeworkRecordDO> getHomeworkListByLessonRecordId(Long lessonRecordId);

    /**
     * 删除课时学习记录下的学员视角试学作业记录；正式作业记录不受影响
     *
     * @param lessonRecordIds 课时学习记录编号集合
     */
    void deletePreviewHomeworkRecordsByLessonRecordIds(Collection<Long> lessonRecordIds);

    /**
     * 删除课时学习记录下指定计划归属的作业记录，用于重置学习记录
     *
     * @param lessonRecordIds 课时学习记录编号集合
     * @param planId          计划编号；自主选课为 0，学员视角试学为 -1
     */
    void deleteHomeworkListByLessonRecordIds(Collection<Long> lessonRecordIds, Long planId);

    /**
     * 批改通过，并置课时完成
     *
     * @param approveReqVO 批改信息
     * @param userId       批改人用户编号
     */
    void approveHomework(LmsTeachingHomeworkApproveReqVO approveReqVO, Long userId);

    /**
     * 退回重交，提交后通知学员；提交即完课的作业不允许退回
     *
     * @param rejectReqVO 退回信息
     * @param userId      批改人用户编号
     */
    void rejectHomework(LmsTeachingHomeworkRejectReqVO rejectReqVO, Long userId);

}
