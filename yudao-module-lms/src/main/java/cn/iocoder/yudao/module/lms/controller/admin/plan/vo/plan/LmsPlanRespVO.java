package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 培训计划 Response VO")
@Data
public class LmsPlanRespVO {

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "计划名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "新员工入职培训")
    private String name;

    @Schema(description = "分类编号", example = "0")
    private Long categoryId;

    @Schema(description = "分类名称", example = "合规培训")
    private String categoryName;

    @Schema(description = "封面地址", example = "https://www.iocoder.cn/a.png")
    private String coverUrl;

    @Schema(description = "简介", example = "入职第一课")
    private String description;

    @Schema(description = "计划图文详情", example = "<p>详情</p>")
    private String content;

    @Schema(description = "班务公告", example = "周五统一开班")
    private String notice;

    @Schema(description = "班务公告发布时间")
    private LocalDateTime noticeTime;

    @Schema(description = "培训方式，参见 LmsPlanTrainModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer trainMode;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime startTime;

    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime endTime;

    @Schema(description = "计划状态，参见 LmsPlanStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer status;

    @Schema(description = "发布时间")
    private LocalDateTime publishTime;

    @Schema(description = "入班方式，参见 LmsPlanJoinModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer joinMode;

    @Schema(description = "报名截止时间")
    private LocalDateTime enrollEndTime;

    @Schema(description = "开班后是否允许延迟报名", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    private Boolean allowLateEnroll;

    @Schema(description = "名额上限", requiredMode = Schema.RequiredMode.REQUIRED, example = "50")
    private Integer maxCount;

    @Schema(description = "已占名额人数", requiredMode = Schema.RequiredMode.REQUIRED, example = "20")
    private Integer enrolledCount;

    @Schema(description = "人群范围，参见 LmsPlanScopeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer scopeType;

    @Schema(description = "部门或岗位编号列表", example = "[1, 2]")
    private List<Long> scopeIds;

    @Schema(description = "是否必修课按序解锁", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean enforceCourseOrder;

    @Schema(description = "结业证书模板编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long certificateTemplateId;

    @Schema(description = "结业证书有效天数", requiredMode = Schema.RequiredMode.REQUIRED, example = "365")
    private Integer certificateValidDays;

    @Schema(description = "来源计划编号", example = "0")
    private Long sourcePlanId;

    @Schema(description = "负责人用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long ownerUserId;

    @Schema(description = "负责人昵称", example = "张三")
    private String ownerUserNickname;

    @Schema(description = "协作者/助教用户编号数组", example = "[2, 3]")
    private List<Long> assistantUserIds;

    @Schema(description = "协作者/助教昵称数组", example = "[\"李四\", \"王五\"]")
    private List<String> assistantUserNicknames;

    @Schema(description = "归属部门编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Long deptId;

    @Schema(description = "归属部门名称", example = "研发部")
    private String deptName;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
