package cn.iocoder.yudao.module.lms.controller.admin.course.vo.course;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.file.LmsFileRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 课程 Response VO")
@Data
public class LmsCourseRespVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "课程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息安全必修课")
    private String name;

    @Schema(description = "分类编号数组", requiredMode = Schema.RequiredMode.REQUIRED, example = "[1024, 2048]")
    private List<Long> categoryIds;

    @Schema(description = "分类名称数组", example = "[\"合规培训\"]")
    private List<String> categoryNames;

    @Schema(description = "封面图地址", example = "https://www.iocoder.cn/a.png")
    private String coverUrl;

    @Schema(description = "课程短简介", example = "全员必修")
    private String introduction;

    @Schema(description = "课程详情，富文本", example = "<p>课程详情</p>")
    private String description;

    @Schema(description = "课程状态，参见 LmsCourseStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "上架时间；未来时间表示定时上架")
    private LocalDateTime publishTime;

    @Schema(description = "是否即将上线预告", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean upcoming;

    @Schema(description = "是否禁止自主选课", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean disableSelfLearning;

    @Schema(description = "是否按顺序解锁课时", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean sequential;

    @Schema(description = "是否允许拖动进度", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean allowDrag;

    @Schema(description = "是否允许倍速播放", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean allowSpeed;

    @Schema(description = "是否需要学员完课合规承诺", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean requireAcknowledgement;

    @Schema(description = "合规承诺文案", requiredMode = Schema.RequiredMode.REQUIRED, example = "本人已认真学习全部内容，并承诺遵守相关规定")
    private String acknowledgementText;

    @Schema(description = "是否需要讲师当面签字核验", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean requireSignOff;

    @Schema(description = "完课奖励学分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.5")
    private BigDecimal credit;

    @Schema(description = "完课证书模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long certificateTemplateId;

    @Schema(description = "证书有效天数", requiredMode = Schema.RequiredMode.REQUIRED, example = "365")
    private Integer certificateValidDays;

    @Schema(description = "课时总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer lessonCount;

    @Schema(description = "课程总时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "3600")
    private Integer totalDuration;

    @Schema(description = "学习人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "128")
    private Integer studentCount;

    @Schema(description = "附件列表")
    private List<LmsFileRespVO> attachments;

    @Schema(description = "讲师编号列表", example = "[1, 2]")
    private List<Long> lecturerIds;

    @Schema(description = "讲师姓名列表", example = "[\"张三\"]")
    private List<String> lecturerNames;

    @Schema(description = "可见部门编号数组，为空表示全员可见", example = "[100, 101]")
    private List<Long> deptIds;

    @Schema(description = "可见部门名称数组", example = "[\"研发部\"]")
    private List<String> deptNames;

    @Schema(description = "显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer sort;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
