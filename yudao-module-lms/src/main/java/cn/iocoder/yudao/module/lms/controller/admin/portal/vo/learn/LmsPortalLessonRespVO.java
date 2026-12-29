package cn.iocoder.yudao.module.lms.controller.admin.portal.vo.learn;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.math.BigDecimal;

@Schema(description = "管理后台 - LMS 学员课时详情 Response VO")
@Data
public class LmsPortalLessonRespVO {

    @Schema(description = "课时编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "课时名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "第一课")
    private String name;

    @Schema(description = "课时类型，参见 LmsLessonTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer type;

    @Schema(description = "文件地址或外链地址", example = "https://www.iocoder.cn/a.mp4")
    private String url;

    @Schema(description = "图文正文或作业要求", example = "<p>正文</p>")
    private String content;

    @Schema(description = "音视频时长或非视频最低停留时长，单位：秒；0 表示不限制停留", example = "600")
    private Integer duration;

    @Schema(description = "最远观看位置；音视频单位为秒，PDF 为页码", example = "180")
    private Integer maxWatchedPosition;

    @Schema(description = "续播位置；音视频单位为秒，PDF 为页码", example = "120")
    private Integer lastPosition;

    @Schema(description = "有效学习时长，单位：秒", example = "30")
    private Integer effectiveDuration;

    @Schema(description = "学习进度百分比", requiredMode = Schema.RequiredMode.REQUIRED, example = "50.00")
    private BigDecimal progress;

    @Schema(description = "是否完成", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean finished;

}
