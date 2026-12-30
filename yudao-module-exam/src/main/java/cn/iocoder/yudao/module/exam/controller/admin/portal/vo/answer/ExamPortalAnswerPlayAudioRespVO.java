package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 考场播放听力音频 Response VO")
@Data
public class ExamPortalAnswerPlayAudioRespVO {

    @Schema(description = "已播放次数，包含本次", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer audioPlayCount;

    @Schema(description = "播放上限；为空表示不限制", example = "2")
    private Integer audioPlayLimit;

    @Schema(description = "剩余播放次数；为空表示不限制", example = "1")
    private Integer remainingCount;

}
