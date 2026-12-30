package cn.iocoder.yudao.module.lms.dal.dataobject.course;

import cn.iocoder.yudao.framework.mybatis.core.type.LongListTypeHandler;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.certificate.LmsCertificateTemplateDO;
import cn.iocoder.yudao.module.lms.dal.dataobject.lecturer.LmsLecturerDO;
import cn.iocoder.yudao.module.lms.enums.course.LmsCourseStatusEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * LMS 课程 DO
 *
 * @author 芋道源码
 */
@TableName(value = "lms_course", autoResultMap = true)
@KeySequence("lms_course_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LmsCourseDO extends TenantBaseDO {

    /**
     * 课程名称的最大长度
     */
    public static final int NAME_MAX_LENGTH = 128;

    /**
     * 课程编号
     */
    @TableId
    private Long id;
    /**
     * 课程名称
     */
    private String name;
    /**
     * 分类编号数组
     *
     * 关联 {@link LmsCategoryDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> categoryIds;
    /**
     * 讲师编号数组；首位为主讲
     *
     * 关联 {@link LmsLecturerDO#getId()}
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> lecturerIds;
    /**
     * 可见部门编号数组；为空表示全员可见，包含子部门
     *
     * 关联 DeptDO 的 id 字段
     */
    @TableField(typeHandler = LongListTypeHandler.class)
    private List<Long> deptIds;
    /**
     * 封面图 URL
     */
    private String coverUrl;
    /**
     * 课程短简介
     */
    private String introduction;
    /**
     * 课程详情（富文本）
     */
    private String description;
    /**
     * 状态
     *
     * 枚举 {@link LmsCourseStatusEnum}
     */
    private Integer status;
    /**
     * 上架时间；未来时间表示定时上架
     */
    private LocalDateTime publishTime;
    /**
     * 是否即将上线预告
     */
    private Boolean upcoming;
    /**
     * 是否禁止自主选课；true 表示仅计划指派
     */
    private Boolean disableSelfLearning;
    /**
     * 是否按顺序解锁课时
     */
    private Boolean sequential;
    /**
     * 是否允许拖动进度；false 表示防快进
     */
    private Boolean allowDrag;
    /**
     * 是否允许倍速播放
     */
    private Boolean allowSpeed;
    /**
     * 是否需要学员完课合规承诺
     */
    private Boolean requireAcknowledgement;
    /**
     * 合规承诺文案；空时使用默认承诺文案
     */
    private String acknowledgementText;
    /**
     * 是否需要讲师当面签字核验
     */
    private Boolean requireSignOff;
    /**
     * 完课奖励学分；0 表示不奖励
     */
    private BigDecimal credit;
    /**
     * 完课证书模板编号；0 表示不发证
     *
     * 关联 {@link LmsCertificateTemplateDO#getId()}
     */
    private Long certificateTemplateId;
    /**
     * 课程证书有效天数，单位：天；0 表示永久有效
     */
    private Integer certificateValidDays;
    /**
     * 课时总数
     */
    private Integer lessonCount;
    /**
     * 课程总时长，单位：秒；仅统计已发布的音视频课时
     */
    private Integer totalDuration;
    /**
     * 学习人次；统计有效选课人次，不含试学与退课
     */
    private Integer studentCount;
    /**
     * 附件数组
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<Attachment> attachments;
    /**
     * 显示顺序
     */
    private Integer sort;

    /**
     * 附件
     */
    @Data
    public static class Attachment {

        /**
         * 文件名
         */
        private String name;
        /**
         * 文件大小，单位：字节
         */
        private Long fileSize;
        /**
         * 文件扩展名
         */
        private String extension;
        /**
         * 文件访问地址
         */
        private String url;

    }

}
