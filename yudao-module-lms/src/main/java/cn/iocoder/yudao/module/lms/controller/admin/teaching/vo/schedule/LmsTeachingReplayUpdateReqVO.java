package cn.iocoder.yudao.module.lms.controller.admin.teaching.vo.schedule;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Schema(description = "管理后台 - LMS 直播回放地址修改 Request VO")
@Data
public class LmsTeachingReplayUpdateReqVO {

    @Schema(description = "排课编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @NotNull(message = "排课编号不能为空")
    private Long scheduleId;

    @Schema(description = "回放地址，为空表示清除", example = "https://meeting.example.com/replay/1")
    @Size(max = 1024, message = "回放地址长度不能超过 1024 个字符")
    private String replayUrl;

    @AssertTrue(message = "回放地址必须以 http:// 或 https:// 开头")
    @JsonIgnore
    public boolean isReplayUrlValid() {
        return StrUtil.isEmpty(replayUrl) || HttpUtil.isHttp(replayUrl) || HttpUtil.isHttps(replayUrl);
    }

}
