package cn.iocoder.yudao.module.lms.service.teaching.bo;

import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.teaching.LmsHomeworkRecordDO;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 学员本人的课时作业 Response BO
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class LmsMyHomeworkRespBO {

    /**
     * 作业课时
     */
    private LmsCourseLessonDO lesson;
    /**
     * 是否允许提交
     */
    private Boolean canSubmit;
    /**
     * 全部提交轮次，按轮次倒序
     */
    private List<LmsHomeworkRecordDO> histories;

}
