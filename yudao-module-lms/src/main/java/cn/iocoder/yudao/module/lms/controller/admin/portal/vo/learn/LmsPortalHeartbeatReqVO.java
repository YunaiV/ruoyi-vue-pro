package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Schema(description = "管理后台 - LMS 学习心跳 Request VO")
@Data
public class LmsPortalHeartbeatReqVO {

    @Schema(description = "选课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "选课编号不能为空")
    private Long enrollmentId;

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "课时编号不能为空")
    private Long lessonId;

    @Schema(description = "当前播放位置；音视频单位为秒，PDF 为页码，图文与外链传 0", requiredMode = Schema.RequiredMode.REQUIRED, example = "120")
    @NotNull(message = "当前播放位置不能为空")
    @Min(value = 0, message = "当前播放位置不能小于 0")
    private Integer position;

    @Schema(description = "距离上次上报新增的观看时长，单位：秒", requiredMode = Schema.RequiredMode.REQUIRED, example = "15")
    @NotNull(message = "新增的观看时长不能为空")
    @Min(value = 0, message = "新增的观看时长不能小于 0")
    private Integer watchedSeconds;

}
