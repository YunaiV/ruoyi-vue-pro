package cn.iocoder.yudao.module.lms.service.study.bo;

import lombok.Data;

/**
 * 课时学习记录统计 Response BO
 *
 * @author 芋道源码
 */
@Data
public class LmsLessonRecordStatRespBO {

    /**
     * 课时编号
     */
    private Long lessonId;
    /**
     * 开始学习人数，即课时记录数
     */
    private Integer startedCount;
    /**
     * 完成人数，即已完成的课时记录数
     */
    private Integer finishedCount;

}
