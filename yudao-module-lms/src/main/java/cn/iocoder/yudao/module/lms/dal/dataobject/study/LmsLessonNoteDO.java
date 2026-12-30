package cn.iocoder.yudao.module.lms.dal.dataobject.study;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * LMS 课时学习笔记 DO
 *
 * @author 芋道源码
 */
@TableName("lms_lesson_note")
@KeySequence("lms_lesson_note_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsLessonNoteDO extends TenantBaseDO {

    /**
     * 笔记编号
     */
    @TableId
    private Long id;
    /**
     * 学员用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 课程编号
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 课时编号
     *
     * 关联 {@link LmsCourseLessonDO#getId()}
     */
    private Long lessonId;
    /**
     * 笔记内容
     */
    private String content;
    /**
     * 图文划词摘录原文；为空表示普通笔记
     */
    private String quoteText;
    /**
     * 高亮颜色：yellow、green、blue、pink、purple；为空表示无高亮
     */
    private String color;
    /**
     * 音视频记录时间点，单位：秒；0 表示无时间点
     */
    private Integer videoTime;

}
