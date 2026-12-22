package cn.iocoder.yudao.module.ai.dal.dataobject.mcp;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.enums.mcp.AiMcpTransportEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import cn.iocoder.yudao.framework.mybatis.core.type.StringListTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

import java.util.Map;

/**
 * AI MCP 服务 DO
 *
 * @author 芋道源码
 */
@TableName(value = "ai_mcp", autoResultMap = true)
@KeySequence("ai_mcp_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiMcpDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 名称
     */
    private String name;
    /**
     * 传输方式
     *
     * 枚举 {@link AiMcpTransportEnum}；以该列为准，保存时同步写回 {@link #config} 的 transport 字段
     */
    private String transport;
    /**
     * 服务地址，远程必填、本地为空
     *
     * 切换为本地时需要清空，更新时由 AiMcpMapper#updateForSave 主动置空
     */
    private String url;
    /**
     * 请求头，例如说 {"Authorization":"Bearer xxx"}
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private Map<String, String> headers;
    /**
     * 完整 MCP 配置，JSON 对象
     *
     * 远程：{transport, url, headers}；本地：{transport, command, args, env}，不支持指定工作目录
     */
    private String config;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 服务描述：展示在个人、广场、控制台与 Agent 资源选择器
     */
    private String description;
    /**
     * 单次 MCP 请求超时，单位：毫秒
     */
    private Long requestTimeoutMs;
    /**
     * 所属用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long userId;
    /**
     * 是否公开到广场：管理员在控制台公开、下架
     */
    private Boolean publicStatus;
    /**
     * 允许 Agent 使用的工具名列表；为空表示没有勾选任何工具，不向 Agent 暴露；连接配置变更时清空
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> allowedTools;
    /**
     * 调用前需要用户确认的工具名列表，必须在 {@link #allowedTools} 内；为空表示都不需要确认；连接配置变更时清空
     */
    @TableField(typeHandler = StringListTypeHandler.class)
    private List<String> confirmTools;
    /**
     * 工具快照：最近一次测试连接发现的工具（名称、描述、入参 Schema）；连接配置变更时清空
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private List<Tool> toolSchemas;

    /**
     * MCP 工具
     */
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Tool {

        /**
         * 工具名
         */
        private String name;
        /**
         * 工具描述
         */
        private String description;
        /**
         * 入参 JSON Schema；历史快照没有时为空
         */
        private Map<String, Object> inputSchema;

        public Tool(String name, String description) {
            this.name = name;
            this.description = description;
        }

    }

}
