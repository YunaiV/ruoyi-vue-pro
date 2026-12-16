package cn.iocoder.yudao.module.ai1.dal.dataobject.hook;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.enums.script.AiScriptTypeEnum;
import cn.iocoder.yudao.module.ai1.hook.AiAgentHook;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI Hook DO：租户内共享，只在控制台维护；Agent 通过 hook_ids 选用
 *
 * @author 芋道源码
 */
@TableName("ai1_hook")
@KeySequence("ai1_hook_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiHookDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * Hook 名称，同租户唯一；内置 Hook 取类的简单名
     */
    private String name;
    // TODO @AI：也要支持 JS；都支持！
    /**
     * Hook 类型
     *
     * 枚举 {@link AiScriptTypeEnum}，只支持 BEAN（内置）、GROOVY（自定义）；创建后不能修改
     */
    private Integer type;
    /**
     * 说明；内置 Hook 取 {@link AiAgentHook#getDescription()}
     */
    private String description;
    // TODO @AI：如果是 bean，scriptCode 就是 beanName 呀，简化点！
    /**
     * 内置 Hook 的类全名：对应一个实现 {@link AiAgentHook} 的 Spring Bean，由系统同步
     */
    private String className;
    /**
     * 自定义 Hook 的 Groovy 脚本：一个实现 {@link AiAgentHook} 的类
     */
    private String scriptCode;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

}
