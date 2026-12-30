package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.catalog;

import cn.iocoder.yudao.module.lms.controller.admin.course.vo.chapter.LmsCourseChapterRespVO;
import cn.iocoder.yudao.module.lms.controller.admin.lecturer.vo.LmsLecturerRespVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 课程中心课程 Response VO")
@Data
public class LmsPortalCourseRespVO {

    @Schema(description = "课程编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "课程名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "信息安全必修课")
    private String name;

    @Schema(description = "分类编号数组", example = "[1024, 2048]")
    private List<Long> categoryIds;

    @Schema(description = "分类名称数组", example = "[\"合规培训\"]")
    private List<String> categoryNames;

    @Schema(description = "封面图地址", example = "https://www.iocoder.cn/a.png")
    private String coverUrl;

    @Schema(description = "课程短简介", example = "全员必修")
    private String introduction;

    @Schema(description = "完课奖励学分", requiredMode = Schema.RequiredMode.REQUIRED, example = "1.5")
    private BigDecimal credit;

    @Schema(description = "课时总数", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
    private Integer lessonCount;

    @Schema(description = "课程总时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "3600")
    private Integer totalDuration;

    @Schema(description = "学习人次", requiredMode = Schema.RequiredMode.REQUIRED, example = "128")
    private Integer studentCount;

    @Schema(description = "上架时间")
    private LocalDateTime publishTime;

    @Schema(description = "是否即将上线（预告中，暂不可选课）", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean upcoming;

    @Schema(description = "讲师姓名列表", example = "[\"张三\"]")
    private List<String> lecturerNames;

    @Schema(description = "课程状态，参见 LmsCourseStatusEnum 枚举", example = "1")
    private Integer status;

    @Schema(description = "是否禁止自主选课", example = "false")
    private Boolean disableSelfLearning;

    @Schema(description = "是否已收藏", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean favorite;

    @Schema(description = "本人有效选课编号，为空表示未选课", example = "1024")
    private Long enrollmentId;

    // ========== 仅详情返回 ==========

    @Schema(description = "课程详情，富文本", example = "<p>课程详情</p>")
    private String description;

    @Schema(description = "是否按顺序解锁课时", example = "true")
    private Boolean sequential;

    @Schema(description = "完课是否发证", example = "true")
    private Boolean hasCertificate;

    @Schema(description = "讲师列表")
    private List<LmsLecturerRespVO> lecturers;

    @Schema(description = "课程大纲")
    private List<LmsCourseChapterRespVO> chapters;

}
