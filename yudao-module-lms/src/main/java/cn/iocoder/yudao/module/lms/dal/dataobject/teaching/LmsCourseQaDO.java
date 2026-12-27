package cn.iocoder.yudao.module.lms.dal.dataobject.teaching;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.course.LmsCourseLessonDO;
import cn.iocoder.yudao.module.lms.enums.teaching.LmsQaReplyStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * LMS 课程答疑 DO
 *
 * @author 芋道源码
 */
@TableName(value = "lms_course_qa", autoResultMap = true)
@KeySequence("lms_course_qa_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsCourseQaDO extends TenantBaseDO {

    /**
     * 父提问编号 - 顶层提问
     */
    public static final Long PARENT_ID_ROOT = 0L;

    /**
     * 答疑编号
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
     * 课时编号；0 表示课程级提问
     *
     * 关联 {@link LmsCourseLessonDO#getId()}
     */
    private Long lessonId;
    /**
     * 父提问编号
     *
     * 关联 {@link LmsCourseQaDO#getId()}
     */
    private Long parentId;
    /**
     * 发布人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 内容
     */
    private String content;
    /**
     * 图片路径数组
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> picUrls;
    /**
     * 是否教学方回复；包含讲师和管理员
     */
    private Boolean lecturerReply;
    /**
     * 答复状态
     *
     * 枚举 {@link LmsQaReplyStatusEnum}
     */
    private Integer replyStatus;
    /**
     * 未隐藏回复数
     */
    private Integer replyCount;
    /**
     * 最近提问或追问时间；仅顶层提问维护
     */
    private LocalDateTime lastAskTime;
    /**
     * 是否置顶
     */
    private Boolean top;
    /**
     * 是否精华
     */
    private Boolean essence;
    /**
     * 是否隐藏
     */
    private Boolean hidden;
    /**
     * 隐藏原因
     */
    private String hideReason;
    /**
     * 隐藏操作人用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long hideUserId;
    /**
     * 隐藏时间
     */
    private LocalDateTime hideTime;

}
