package cn.iocoder.yudao.module.lms.service.course.bo;

import cn.iocoder.yudao.module.lms.enums.course.LmsLessonTypeEnum;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

// TODO @AI：少了 respbo 么？
/**
 * 课程包 BO，对应课程包 ZIP 内的 course.json
 *
 * @author 芋道源码
 */
@Data
public class LmsCoursePackageBO {

    /**
     * 当前课程包格式版本
     */
    public static final int SCHEMA_VERSION = 1;

    /**
     * 课程包格式版本
     */
    private Integer schemaVersion;
    /**
     * 课程名称
     */
    private String name;
    /**
     * 分类编号数组；导入时仅保留存在且启用的分类
     */
    private List<Long> categoryIds;
    /**
     * 讲师编号数组；导入时仅保留存在且启用的讲师
     */
    private List<Long> lecturerIds;
    /**
     * 可见部门编号数组；导入时仅保留存在且启用的部门
     */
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
     * 是否禁止自主选课
     */
    private Boolean disableSelfLearning;
    /**
     * 是否按顺序解锁课时
     */
    private Boolean sequential;
    /**
     * 是否允许拖动进度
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
     * 合规承诺文案
     */
    private String acknowledgementText;
    /**
     * 是否需要讲师当面签字核验
     */
    private Boolean requireSignOff;
    /**
     * 完课奖励学分
     */
    private BigDecimal credit;
    /**
     * 完课证书模板编号；导入时模板不存在则重置为 0
     */
    private Long certificateTemplateId;
    /**
     * 课程证书有效天数，单位：天
     */
    private Integer certificateValidDays;
    /**
     * 显示顺序
     */
    private Integer sort;
    /**
     * 附件数组
     */
    private List<Attachment> attachments;
    /**
     * 章节数组，按显示顺序排列
     */
    private List<Chapter> chapters;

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

    /**
     * 章节
     */
    @Data
    public static class Chapter {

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
        /**
         * 课时数组，按章内显示顺序排列
         */
        private List<Lesson> lessons;

    }

    /**
     * 课时
     */
    @Data
    public static class Lesson {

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
         * 文件或外链地址
         */
        private String url;
        /**
         * 图文正文或作业要求（HTML 格式）
         */
        private String content;
        /**
         * 音视频时长或非视频最低停留时长，单位：秒
         */
        private Integer duration;
        /**
         * 讲师备注
         */
        private String instructorNotes;
        /**
         * 是否发布
         */
        private Boolean published;
        /**
         * 是否允许未选课试看
         */
        private Boolean preview;
        /**
         * 作业是否提交即完课
         */
        private Boolean completeOnSubmit;
        /**
         * 章内显示顺序
         */
        private Integer sort;

    }

}
