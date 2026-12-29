package cn.iocoder.yudao.module.lms.service.study.bo;

import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseChapterDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsEnrollmentDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsLessonRecordDO;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;
import java.util.Set;

/**
 * 学员学习页的初始化信息 Response BO
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class LmsLearnRespBO {

    /**
     * 选课记录
     */
    private LmsEnrollmentDO enrollment;
    /**
     * 课程
     */
    private LmsCourseDO course;
    /**
     * 章节列表，按大纲顺序排列
     */
    private List<LmsCourseChapterDO> chapters;
    /**
     * 课时列表，按大纲顺序排列
     */
    private List<LmsCourseLessonDO> lessons;
    /**
     * 课时学习记录列表，不包含还没有学习的课时
     */
    private List<LmsLessonRecordDO> records;
    /**
     * 未解锁的课时编号
     */
    private Set<Long> lockedLessonIds;

}
