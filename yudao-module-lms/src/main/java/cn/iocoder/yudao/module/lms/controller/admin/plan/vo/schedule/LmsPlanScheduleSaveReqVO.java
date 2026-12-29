package cn.iocoder.yudao.module.lms.controller.admin.plan.vo.schedule;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.framework.dict.validation.InDict;
import cn.iocoder.yudao.module.lms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.lms.enums.plan.LmsPlanScheduleTypeEnum;
import cn.iocoder.yudao.module.lms.util.LmsPlanScheduleUtils;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 排课新增/修改 Request VO")
@Data
public class LmsPlanScheduleSaveReqVO {

    @Schema(description = "排课编号", example = "1024")
    private Long id;

    @Schema(description = "计划编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "计划编号不能为空")
    private Long planId;

    @Schema(description = "关联课程编号，0 表示无", example = "0")
    private Long courseId;

    @Schema(description = "日程标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "开班典礼")
    @NotBlank(message = "日程标题不能为空")
    @Size(max = 100, message = "日程标题长度不能超过 100 个字符")
    private String title;

    @Schema(description = "排课类型，参见 LmsPlanScheduleTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "排课类型不能为空")
    @InEnum(value = LmsPlanScheduleTypeEnum.class, message = "排课类型必须是 {value}")
    private Integer type;

    @Schema(description = "是否必到场次", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @NotNull(message = "是否必到场次不能为空")
    private Boolean required;

    @Schema(description = "开始时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "开始时间不能为空")
    private LocalDateTime startTime;

    @Schema(description = "结束时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "结束时间不能为空")
    private LocalDateTime endTime;

    @Schema(description = "讲师编号，0 表示无", example = "1")
    private Long lecturerId;

    @Schema(description = "线下地点", example = "A 座 301")
    @Size(max = 255, message = "线下地点长度不能超过 255 个字符")
    private String location;

    @Schema(description = "直播平台，参见字典 lms_live_platform，为空表示无", example = "1")
    @InDict(type = DictTypeConstants.LMS_LIVE_PLATFORM, message = "直播平台必须是 {value}")
    private String livePlatform;

    @Schema(description = "参会链接", example = "https://meeting.example.com/1")
    @Size(max = 1024, message = "参会链接长度不能超过 1024 个字符")
    private String joinUrl;

    @Schema(description = "签到开放时间，为空时使用开始前 30 分钟")
    private LocalDateTime signInStartTime;

    @Schema(description = "签到关闭时间，为空时使用结束时间")
    private LocalDateTime signInEndTime;

    @Schema(description = "迟到宽限，单位：分钟", example = "10")
    @Min(value = 0, message = "迟到宽限不能小于 0")
    private Integer lateMinutes;

    /**
     * 设置直播平台；前端未选择时会传空字符串，统一转成 null，避免被 {@link InDict} 判定为无效的字典值
     *
     * @param livePlatform 直播平台
     * @return 自身
     */
    public LmsPlanScheduleSaveReqVO setLivePlatform(String livePlatform) {
        this.livePlatform = StrUtil.emptyToNull(livePlatform);
        return this;
    }

    @AssertTrue(message = "排课结束时间必须晚于开始时间")
    @JsonIgnore
    public boolean isTimeValid() {
        return startTime == null || endTime == null || endTime.isAfter(startTime);
    }

    @AssertTrue(message = "签到关闭时间必须晚于签到开放时间")
    @JsonIgnore
    public boolean isSignInTimeValid() {
        if (startTime == null || endTime == null) {
            return true;
        }
        return LmsPlanScheduleUtils.getSignInEndTime(signInEndTime, endTime)
                .isAfter(LmsPlanScheduleUtils.getSignInStartTime(signInStartTime, startTime));
    }

    @AssertTrue(message = "参会链接必须以 http:// 或 https:// 开头")
    @JsonIgnore
    public boolean isJoinUrlValid() {
        return StrUtil.isEmpty(joinUrl) || HttpUtil.isHttp(joinUrl) || HttpUtil.isHttps(joinUrl);
    }

}
