package cn.iocoder.yudao.module.ai.dal.dataobject.skill;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.ToString;
import lombok.EqualsAndHashCode;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 技能 DO
 *
 * 由用户在“Skills 配置”中创建、导入并维护；管理员只在控制台公开、下架。Agent 通过 {@link cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO#getSkillIds()} 绑定，
 * 对话时由模型按需只读读取，不物化到磁盘、不执行脚本
 *
 * @author 芋道源码
 */
@TableName("ai_skill")
@KeySequence("ai_skill_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSkillDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 技能名称
     *
     * 同一租户同一所有者下规范名（忽略大小写）唯一，创建后不可修改；保留输入的大小写，
     * 仅支持字母、数字、中划线，最多 100 个字符，必须与 SKILL.md 头信息的 name 一致
     */
    private String name;
    /**
     * 技能简介
     *
     * 只保存给人阅读的简介，用于列表与市场展示；修改 SKILL.md 不联动覆盖。
     * 模型看到的说明取自 SKILL.md 头信息的 description
     */
    private String description;
    /**
     * 版本，仅作文本标记
     */
    private String version;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;
    /**
     * 所有者编号
     *
     * 关联 {@link cn.iocoder.yudao.module.system.dal.dataobject.user.AdminUserDO#getId()}
     */
    private Long userId;
    /**
     * 是否公开到市场
     *
     * 公开后同租户所有用户可浏览并在 Agent 中绑定；仅管理员可上架、下架，公开后本人仍可编辑
     */
    private Boolean publicStatus;

}
