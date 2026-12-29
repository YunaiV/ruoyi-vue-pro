package cn.iocoder.yudao.module.lms.dal.dataobject.course;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * LMS 课程课时 DO
 *
 * @author 芋道源码
 */
@TableName("lms_course_lesson")
@KeySequence("lms_course_lesson_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsCourseLessonDO extends TenantBaseDO {

    /**
     * 课时编号
     */
    @TableId
    private Long id;
    /**
     * 课程编号
     *
     * 冗余 {@link LmsCourseChapterDO#getCourseId()}
     */
    private Long courseId;
    /**
     * 章节编号
     *
     * 关联 {@link LmsCourseChapterDO#getId()}
     */
    private Long chapterId;
    /**
     * 课时名称
     */
    private String name;
    /**
     * 类型
     *
     * 枚举 {@link LmsLessonTypeEnum}
     */
    private Integer type;
    /**
     * 文件或外链地址；视频、音频、PDF 或外链课时使用
     */
    private String url;
    /**
     * 图文正文或作业要求（HTML 格式）；图文或作业课时使用
     */
    private String content;
    // TODO @AI：agents md增加下。如果 0 不限制，并且代码里有使用，需要在当前类枚举下，避免 magic number 噢；
    /**
     * 音视频时长或非视频最低停留时长，单位：秒；0 表示不限制
     */
    private Integer duration;
    /**
     * 讲师备注
     */
    private String instructorNotes;
    /**
     * 是否发布：false 草稿，仅管理端可见；true 已发布，学员可见
     */
    private Boolean published;
    /**
     * 是否允许未选课试看
     */
    private Boolean preview;
    /**
     * 作业是否提交即完课；仅作业课时有效，false 批改通过完课，true 提交即完课
     */
    private Boolean completeOnSubmit;
    /**
     * 章内显示顺序
     */
    private Integer sort;

}
