package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.monitor;

import cn.iocoder.yudao.module.exam.dal.dataobject.answer.ExamAnswerEventDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 答卷事件 Response VO")
@Data
public class ExamAnswerEventRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "事件类型，参见 ExamEventTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer eventType;

    @Schema(description = "离开时长，单位：毫秒", example = "14000")
    private Long durationMs;

    @Schema(description = "事件内容")
    private ExamAnswerEventDO.Payload payload;

    @Schema(description = "操作人编号，为空表示系统或考生触发", example = "1")
    private Long operatorUserId;
    @Schema(description = "操作人姓名", example = "芋道")
    private String operatorUserName;

    @Schema(description = "考生 IP", example = "127.0.0.1")
    private String userIp;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
