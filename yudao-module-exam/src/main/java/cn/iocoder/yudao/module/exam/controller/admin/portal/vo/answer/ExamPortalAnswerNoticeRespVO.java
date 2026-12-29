package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 考场监考通知 VO")
@Data
public class ExamPortalAnswerNoticeRespVO {

    @Schema(description = "事件编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "事件类型，参见 ExamEventTypeEnum 枚举；只包含警告、补时", requiredMode = Schema.RequiredMode.REQUIRED, example = "11")
    private Integer eventType;

    @Schema(description = "通知内容", example = "请勿切换窗口")
    private String message;

    @Schema(description = "补时，单位：分钟", example = "10")
    private Integer minutes;

    @Schema(description = "发送时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
