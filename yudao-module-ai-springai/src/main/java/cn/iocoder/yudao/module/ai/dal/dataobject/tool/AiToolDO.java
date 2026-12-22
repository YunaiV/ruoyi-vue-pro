package cn.iocoder.yudao.module.ai.dal.dataobject.tool;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.enums.common.AiScriptTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 工具 DO
 *
 * 内置工具绑定一个 Spring Bean，自定义工具在线编写 Groovy / JavaScript 脚本；Agent 通过 toolIds 挂载
 *
 * @author 芋道源码
 */
@TableName("ai_tool")
@KeySequence("ai_tool_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiToolDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 工具标识：对模型暴露的函数名，唯一
     */
    private String code;
    /**
     * 工具名称
     */
    private String name;
    /**
     * 工具描述：发给模型，用于判断何时调用
     */
    private String description;
    // TODO @AI：有对应的字典么？
    /**
     * 工具分类
     */
    private String category;
    /**
     * 工具类型
     *
     * 枚举 {@link AiScriptTypeEnum}：BEAN 为内置工具，GROOVY、JAVASCRIPT 为自定义脚本工具
     */
    private Integer type;
    /**
     * 入参 JSON Schema；为空时使用空的 object Schema（内置工具为 ToolCallback 时取其自身的 Schema）
     */
    private String inputSchema;
    /**
     * 出参 JSON Schema：只用于说明，不参与校验
     */
    private String outputSchema;
    // TODO @AI：同 script；工作流也一起改了。
    /**
     * Spring Bean 名称，内置工具使用
     */
    private String beanName;
    /**
     * 脚本代码，自定义工具使用
     */
    private String scriptCode;
    /**
     * 调用前是否需要用户确认
     */
    private Boolean needConfirm;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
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
     * 版本号，例如 1.0.0
     */
    private String version;

}
