package cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo;

import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.mcp.AiMcpTransportEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.Map;

/**
 * 管理后台 - AI MCP 测试连接 Request VO：只包含实际连接需要的字段，不写库
 *
 * @author 芋道源码
 */
@Schema(description = "管理后台 - AI MCP 测试连接 Request VO")
@Data
public class AiMcpTestReqVO {

    @Schema(description = "传输方式，参见 AiMcpTransportEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "http")
    @NotEmpty(message = "传输方式不能为空")
    @InEnum(AiMcpTransportEnum.class)
    private String transport;

    @Schema(description = "服务地址，远程必填；为空时取 config 中的 url", example = "http://127.0.0.1:8081/mcp")
    @Size(max = 200, message = "服务地址长度不能超过 200 个字符")
    private String url;

    @Schema(description = "请求头，远程配置以此字段为准", example = "{\"Authorization\":\"Bearer xxx\"}")
    private Map<String, String> headers;

    @Schema(description = "完整 MCP 配置，JSON 对象；本地必填 command", example = "{\"transport\":\"stdio\",\"command\":\"npx\",\"args\":[\"-y\",\"xxx\"]}")
    private String config;

    @Schema(description = "单次请求超时时间，单位：毫秒；为空时默认 60000，测试时不超过 30000", example = "60000")
    @Min(value = 1000, message = "请求超时时间不能小于 1000 毫秒")
    @Max(value = 600000, message = "请求超时时间不能大于 600000 毫秒")
    private Long requestTimeoutMs;

    @AssertTrue(message = "请求头长度不能超过 500 个字符")
    @JsonIgnore
    public boolean isHeadersValid() {
        return MapUtil.isEmpty(headers) || JsonUtils.toJsonString(headers).length() <= 500;
    }

}
