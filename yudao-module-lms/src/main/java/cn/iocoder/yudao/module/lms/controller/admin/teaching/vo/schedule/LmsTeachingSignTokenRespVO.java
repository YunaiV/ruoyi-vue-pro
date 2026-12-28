package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - LMS 签到口令 Response VO")
@Data
public class LmsTeachingSignTokenRespVO {

    @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long scheduleId;

    @Schema(description = "6 位数字口令", requiredMode = Schema.RequiredMode.REQUIRED, example = "102938")
    private String code;

    @Schema(description = "二维码内容，由排课编号与口令组成", requiredMode = Schema.RequiredMode.REQUIRED, example = "LMS_SIGN:1024:102938")
    private String qrContent;

    @Schema(description = "过期时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime expireTime;

}
