package cn.iocoder.yudao.module.lms.service.teaching;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.portal.vo.homework.LmsPortalHomeworkSubmitReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkApproveReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.homework.LmsTeachingHomeworkRejectReqVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;

import java.util.List;

/**
 * LMS 作业 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsHomeworkService {

    /**
     * 学员提交作业，只允许首次提交或退回后重交
     *
     * @param userId      学员用户编号
     * @param submitReqVO 提交信息
     * @return 作业记录编号
     */
    Long submitHomework(Long userId, LmsPortalHomeworkSubmitReqVO submitReqVO);

    /**
     * 查询学员本人的课时作业
     *
     * @param userId       学员用户编号
     * @param enrollmentId 选课编号
     * @param lessonId     课时编号
     * @return 学员作业
     */
    LmsPortalHomeworkRespVO getMyHomework(Long userId, Long enrollmentId, Long lessonId);

    /**
     * 查询作业批改分页，默认只查询本人课程
     *
     * @param userId    用户编号
     * @param pageReqVO 分页查询
     * @return 作业分页
     */
    PageResult<LmsHomeworkRecordDO> getHomeworkPage(Long userId, LmsTeachingHomeworkPageReqVO pageReqVO);

    /**
     * 查询作业，校验课程归属
     *
     * @param userId 用户编号
     * @param id     作业记录编号
     * @return 作业记录
     */
    LmsHomeworkRecordDO getHomework(Long userId, Long id);

    /**
     * 查询课时学习记录的全部提交轮次
     *
     * @param lessonRecordId 课时学习记录编号
     * @return 作业记录列表，按轮次倒序
     */
    List<LmsHomeworkRecordDO> getHomeworkList(Long lessonRecordId);

    /**
     * 批改通过，并置课时完成
     *
     * @param userId       批改人用户编号
     * @param approveReqVO 批改信息
     */
    void approveHomework(Long userId, LmsTeachingHomeworkApproveReqVO approveReqVO);

    /**
     * 退回重交，提交后通知学员
     *
     * @param userId      批改人用户编号
     * @param rejectReqVO 退回信息
     */
    void rejectHomework(Long userId, LmsTeachingHomeworkRejectReqVO rejectReqVO);

}
