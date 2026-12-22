
package cn.iocoder.yudao.module.pay.controller.admin.notify.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 回调通知的明细 Response VO")
@Data
public class PayNotifyTaskDetailRespVO extends PayNotifyTaskRespVO {

    @Schema(description = "回调日志列表")
    private List<Log> logs;

    @Schema(description = "管理后台 - 回调日志")
    @Data
    public static class Log {

        @Schema(description = "日志编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "8848")
        private Long id;

        @Schema(description = "通知状态，参见 PayNotifyStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "10")
        private Byte status;

        @Schema(description = "当前通知次数", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
        private Byte notifyTimes;

        @Schema(description = "HTTP 响应结果", requiredMode = Schema.RequiredMode.REQUIRED, example = "{\"code\":0,\"data\":true,\"msg\":\"\"}")
        private String response;

        @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
        private LocalDateTime createTime;

    }

}
