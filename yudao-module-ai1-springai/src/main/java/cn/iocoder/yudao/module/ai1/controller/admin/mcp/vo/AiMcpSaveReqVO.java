package cn.iocoder.yudao.module.ai1.controller.admin.mcp.vo;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.ai1.enums.mcp.AiMcpTransportEnum;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI MCP 新增/修改 Request VO")
@Data
public class AiMcpSaveReqVO {

    @Schema(description = "编号", example = "1024")
    private Long id;

    @Schema(description = "名称；只更新允许的工具时不传", example = "天气查询")
    @Size(max = 100, message = "名称长度不能超过 100 个字符")
    private String name;

    @Schema(description = "传输方式，参见 AiMcpTransportEnum 枚举；只更新允许的工具时不传", example = "http")
    @InEnum(AiMcpTransportEnum.class)
    private String transport;

    @Schema(description = "服务地址，远程必填；为空时取 config 中的 url", example = "http://127.0.0.1:8081/mcp")
    @Size(max = 200, message = "服务地址长度不能超过 200 个字符")
    private String url;

    @Schema(description = "请求头，远程配置以此字段为准；为空时清空请求头", example = "{\"Authorization\":\"Bearer xxx\"}")
    private Map<String, String> headers;

    @Schema(description = "完整 MCP 配置，JSON 对象；本地必填 command", example = "{\"transport\":\"stdio\",\"command\":\"npx\",\"args\":[\"-y\",\"xxx\"]}")
    private String config;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举；只更新允许的工具时不传", example = "0")
    @InEnum(CommonStatusEnum.class)
    private Integer status;

    @Schema(description = "描述", example = "查询城市天气")
    @Size(max = 500, message = "描述长度不能超过 500 个字符")
    private String description;

    @Schema(description = "单次请求超时时间，单位：毫秒；为空时默认 60000", example = "60000")
    @Min(value = 1000, message = "请求超时时间不能小于 1000 毫秒")
    @Max(value = 600000, message = "请求超时时间不能大于 600000 毫秒")
    private Long requestTimeoutMs;

    @Schema(description = "允许的工具名列表；null 表示保持不变，空列表表示清空。新建时至少一个，服务端按当前连接配置实时校验；"
            + "编辑时须来自已保存的工具快照，连接配置变化或超出快照时服务端按当前连接配置实时校验，并刷新工具快照", example = "[\"get_weather\"]")
    @NotEmpty(message = "请先测试连接，并至少勾选一个允许 Agent 使用的工具", groups = CreateGroup.class)
    private List<String> allowedTools;

    @Schema(description = "调用前需要用户确认的工具名列表；null 表示保持不变，空列表表示清空。必须在允许的工具内", example = "[\"delete_file\"]")
    private List<String> confirmTools;

    @AssertTrue(message = "名称、传输方式、状态不能为空")
    @JsonIgnore
    public boolean isFormValid() {
        return isAllowedToolsOnly() || (StrUtil.isNotEmpty(name) && StrUtil.isNotEmpty(transport) && status != null);
    }

    /**
     * 新建不能只传允许的工具；提交了表单字段时的完整性由 {@link #isFormValid()} 校验
     */
    @AssertTrue(message = "名称、传输方式、状态不能为空", groups = CreateGroup.class)
    @JsonIgnore
    public boolean isCreateFormValid() {
        return !isAllowedToolsOnly();
    }

    /**
     * 是否只更新允许的工具：除编号、允许的工具外，表单字段都未提交
     */
    @JsonIgnore
    public boolean isAllowedToolsOnly() {
        return name == null && transport == null && url == null && headers == null && config == null
                && status == null && description == null && requestTimeoutMs == null;
    }

    @AssertTrue(message = "请求头长度不能超过 500 个字符")
    @JsonIgnore
    public boolean isHeadersValid() {
        return MapUtil.isEmpty(headers) || JsonUtils.toJsonString(headers).length() <= 500;
    }

    /**
     * 校验分组：新建，必须提交完整表单，且至少勾选一个允许的工具
     */
    public interface CreateGroup {
    }

}
