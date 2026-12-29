package cn.iocoder.yudao.module.lms.service.study.bo;

import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 学员访问课时的校验结果 Response BO
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class LmsLessonAccessRespBO {

    /**
     * 选课记录
     */
    private LmsEnrollmentDO enrollment;
    /**
     * 课程
     */
    private LmsCourseDO course;
    /**
     * 课时
     */
    private LmsCourseLessonDO lesson;
    /**
     * 课时学习记录，未学习时为空
     */
    private LmsLessonRecordDO record;

}
