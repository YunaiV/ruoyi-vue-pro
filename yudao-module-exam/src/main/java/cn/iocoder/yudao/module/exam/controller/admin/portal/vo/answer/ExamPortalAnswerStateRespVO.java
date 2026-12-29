package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.answer;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

// TODO DONE @AI：take 好像不是个表？（先讨论）；已按表名 exam_answer 对齐为 ExamPortalAnswerController（/exam/portal/answer）与 ExamPortalAnswer*VO，前端 API 同步更新
@Schema(description = "管理后台 - 考场状态 Response VO")
@Data
public class ExamPortalAnswerStateRespVO {

    @Schema(description = "结果，参见 ExamTakeResultEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer result;

    @Schema(description = "服务器时间，用于校准倒计时", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime serverTime;

    @Schema(description = "答卷的截止时间")
    private LocalDateTime deadlineTime;

    @Schema(description = "切屏次数", example = "1")
    private Integer switchCount;

    @Schema(description = "切屏上限；0 表示只记录", example = "5")
    private Integer maxSwitchCount;

    @Schema(description = "最近的监考通知列表，按发送时间正序；前端按事件编号去重")
    private List<ExamPortalAnswerNoticeRespVO> notices;

}
