package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.plan;

import cn.hutool.core.collection.CollUtil;
import cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils;
import cn.iocoder.yudao.framework.common.util.object.ObjectUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanJoinModeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScopeTypeEnum;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanTrainModeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - LMS 培训计划新增/修改 Request VO")
@Data
public class LmsPlanSaveReqVO {

    @Schema(description = "计划编号", example = "1024")
    private Long id;

    @Schema(description = "计划名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "新员工入职培训")
    @NotBlank(message = "计划名称不能为空")
    @Size(max = 100, message = "计划名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "分类编号，0 表示未分类", example = "0")
    private Long categoryId;

    @Schema(description = "封面地址", example = "https://www.iocoder.cn/a.png")
    @Size(max = 512, message = "封面地址长度不能超过 512 个字符")
    private String coverUrl;

    @Schema(description = "简介", example = "入职第一课")
    @Size(max = 500, message = "简介长度不能超过 500 个字符")
    private String description;

    @Schema(description = "计划图文详情", example = "<p>详情</p>")
    private String content;

    @Schema(description = "班务公告", example = "周五统一开班")
    @Size(max = 5000, message = "班务公告长度不能超过 5000 个字符")
    private String notice;

    @Schema(description = "培训方式，参见 LmsPlanTrainModeEnum 枚举，新增时为空则使用线上", example = "1")
    @InEnum(value = LmsPlanTrainModeEnum.class, message = "培训方式必须是 {value}")
    private Integer trainMode;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;

    @Schema(description = "入班方式，参见 LmsPlanJoinModeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "入班方式不能为空")
    @InEnum(value = LmsPlanJoinModeEnum.class, message = "入班方式必须是 {value}")
    private Integer joinMode;

    @Schema(description = "报名截止时间，为空时使用结束时间")
    private LocalDateTime enrollEndTime;

    @Schema(description = "开班后是否允许延迟报名", example = "true")
    private Boolean allowLateEnroll;

    @Schema(description = "名额上限，0 表示不限", requiredMode = Schema.RequiredMode.REQUIRED, example = "50")
    @NotNull(message = "名额上限不能为空")
    @Min(value = 0, message = "名额上限不能小于 0")
    private Integer maxCount;

    @Schema(description = "人群范围，参见 LmsPlanScopeTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "人群范围不能为空")
    @InEnum(value = LmsPlanScopeTypeEnum.class, message = "人群范围必须是 {value}")
    private Integer scopeType;

    @Schema(description = "部门或岗位编号列表", example = "[1, 2]")
    private List<Long> scopeIds;

    @Schema(description = "是否必修课按序解锁", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    @NotNull(message = "是否必修课按序解锁不能为空")
    private Boolean enforceCourseOrder;

    @Schema(description = "结业证书模板编号，0 表示不发证", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "结业证书模板编号不能为空")
    @Min(value = 0, message = "结业证书模板编号不能小于 0")
    private Long certificateTemplateId;

    @Schema(description = "结业证书有效天数，0 表示永久有效", requiredMode = Schema.RequiredMode.REQUIRED, example = "365")
    @NotNull(message = "结业证书有效天数不能为空")
    @Min(value = 0, message = "结业证书有效天数不能小于 0")
    private Integer certificateValidDays;

    @Schema(description = "负责人用户编号，为空时使用当前用户", example = "1")
    private Long ownerUserId;

    @Schema(description = "协作者/助教用户编号数组", example = "[2, 3]")
    @Size(max = 20, message = "协作者/助教不能超过 20 人")
    private List<Long> assistantUserIds;

    @AssertTrue(message = "结束时间必须晚于开始时间")
    @JsonIgnore
    public boolean isTimeValid() {
        return startTime == null || endTime == null || endTime.isAfter(startTime);
    }

    @AssertTrue(message = "报名截止时间不能晚于计划结束时间")
    @JsonIgnore
    public boolean isEnrollEndTimeValid() {
        return enrollEndTime == null || endTime == null || LocalDateTimeUtils.isBeforeOrEqual(enrollEndTime, endTime);
    }

    @AssertTrue(message = "请选择培训计划的人群范围")
    @JsonIgnore
    public boolean isScopeIdsValid() {
        if (ObjectUtils.equalsAny(scopeType, LmsPlanScopeTypeEnum.DEPT.getType(), LmsPlanScopeTypeEnum.POST.getType())) {
            return CollUtil.isNotEmpty(scopeIds);
        }
        return true;
    }

}
