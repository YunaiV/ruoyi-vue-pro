package cn.iocoder.yudao.module.ai1.controller.admin.sandbox.vo.config;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.sandbox.AiSandboxBackendTypeEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 沙箱配置新增/修改 Request VO")
@Data
public class AiSandboxConfigSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "配置名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "Python 沙箱")
    @NotBlank(message = "配置名称不能为空")
    @Size(max = 64, message = "配置名称长度不能超过 64 个字符")
    private String name;

    @Schema(description = "执行后端，参见 AiSandboxBackendTypeEnum 枚举；Runner 在宿主机执行，需部署开启；创建后不能修改", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @NotNull(message = "执行后端不能为空")
    @InEnum(AiSandboxBackendTypeEnum.class)
    private Integer backendType;

    @Schema(description = "容器镜像，Docker 必填；建议带 digest 固定版本", example = "python:3.12-slim")
    @Size(max = 255, message = "容器镜像长度不能超过 255 个字符")
    private String image;

    @Schema(description = "后端参数")
    @Valid
    private BackendConfig backendConfig;

    @Schema(description = "工作目录根：执行 worker 上可访问的绝对路径", requiredMode = Schema.RequiredMode.REQUIRED, example = "/data/ai1-sandbox")
    @NotBlank(message = "工作目录根不能为空")
    @Size(max = 512, message = "工作目录根长度不能超过 512 个字符")
    private String workspaceRoot;

    @Schema(description = "闲置回收时间，单位：秒；Docker 使用，为空时默认 1200", example = "1200")
    @Positive(message = "闲置回收时间必须是正整数")
    private Integer idleTimeoutSeconds;

    @Schema(description = "是否跨会话复用容器：同一用户在同一 Agent 下的会话共用一个容器，各用子目录；默认关闭", example = "false")
    private Boolean reuseEnabled;

    @Schema(description = "允许使用的用户编号；为空表示不授权任何用户", example = "[1, 2]")
    private List<Long> userIds;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "状态不能为空")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @AssertTrue(message = "Docker 沙箱必须填写容器镜像，且不能以 - 开头、不能包含空白")
    @JsonIgnore
    public boolean isImageValid() {
        // 只校验 Docker（其它后端不保存镜像）；按去掉两端空白后的值：不能以 - 开头，避免被 docker 当作参数
        if (!AiSandboxBackendTypeEnum.isDocker(backendType)) {
            return true;
        }
        String trimImage = StrUtil.trim(image);
        return StrUtil.isNotEmpty(trimImage) && !StrUtil.startWith(trimImage, "-") && !StrUtil.containsBlank(trimImage);
    }

    @Schema(description = "后端参数")
    @Data
    public static class BackendConfig {

        @Schema(description = "CPU 上限，为空时默认 1", example = "1")
        @DecimalMin(value = "0.1", message = "CPU 上限不能小于 0.1")
        @DecimalMax(value = "64", message = "CPU 上限不能大于 64")
        private Double cpus;

        @Schema(description = "内存上限，单位：MB；为空时默认 1024", example = "1024")
        @Min(value = 64, message = "内存上限不能小于 64 MB")
        @Max(value = 262144, message = "内存上限不能大于 262144 MB")
        private Integer memoryMb;

        @Schema(description = "进程数上限，为空时默认 256", example = "256")
        @Min(value = 16, message = "进程数上限不能小于 16")
        @Max(value = 65536, message = "进程数上限不能大于 65536")
        private Integer pidsLimit;

        @Schema(description = "是否允许外网，默认禁止", example = "false")
        private Boolean networkEnabled;

    }

}
