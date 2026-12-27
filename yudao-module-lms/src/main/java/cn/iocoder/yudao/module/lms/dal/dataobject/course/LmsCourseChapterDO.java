package cn.iocoder.yudao.module.lms.dal.dataobject.course;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * LMS 课程章节 DO
 *
 * @author 芋道源码
 */
@TableName("lms_course_chapter")
@KeySequence("lms_course_chapter_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsCourseChapterDO extends TenantBaseDO {

    /**
     * 章节编号
     */
    @TableId
    private Long id;
    /**
     * 课程编号
     *
     * 关联 {@link LmsCourseDO#getId()}
     */
    private Long courseId;
    /**
     * 章节名称
     */
    private String name;
    /**
     * 章节说明
     */
    private String description;
    /**
     * 显示顺序
     */
    private Integer sort;

}
