package cn.iocoder.yudao.module.exam.controller.admin.exam.vo.statistics;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 作弊与违纪事件 Response VO")
@Data
public class ExamCheatEventRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "答卷编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long answerId;

    @Schema(description = "考生用户编号", example = "1")
    private Long userId;
    @Schema(description = "考生姓名", example = "芋道")
    private String nickname;
    @Schema(description = "考生部门名称", example = "生产制造部")
    private String deptName;

    @Schema(description = "事件类型，参见 ExamEventTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    private Integer eventType;

    @Schema(description = "警告内容或作废原因；切屏时为空", example = "请勿交头接耳")
    private String message;

    @Schema(description = "考生 IP；监考操作时为空", example = "127.0.0.1")
    private String userIp;

    @Schema(description = "发生时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
