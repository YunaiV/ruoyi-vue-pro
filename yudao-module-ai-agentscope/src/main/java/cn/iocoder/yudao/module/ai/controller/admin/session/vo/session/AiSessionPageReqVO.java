package cn.iocoder.yudao.module.ai.controller.admin.session.vo.session;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.common.util.date.DateUtils.FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND;

@Schema(description = "管理后台 - AI 会话分页 Request VO")
@Data
public class AiSessionPageReqVO extends PageParam {

    @Schema(description = "Agent 编号", example = "1")
    private Long agentId;

    @Schema(description = "标题，模糊匹配", example = "航速")
    private String title;

    @Schema(description = "用户编号", example = "1")
    private Long userId;

    @Schema(description = "创建时间")
    @DateTimeFormat(pattern = FORMAT_YEAR_MONTH_DAY_HOUR_MINUTE_SECOND)
    @Size(min = 2, max = 2, message = "创建时间范围格式不正确")
    private LocalDateTime[] createTime;

    @Schema(description = "沙箱配置编号", example = "1")
    private Long sandboxConfigId;

    @Schema(description = "沙箱实例编号；有值时也包含子 Agent 会话", example = "1024")
    private Long sandboxInstanceId;

}
