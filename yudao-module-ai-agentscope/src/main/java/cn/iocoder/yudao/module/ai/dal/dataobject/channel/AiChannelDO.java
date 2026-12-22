package cn.iocoder.yudao.module.ai.dal.dataobject.channel;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.channel.config.AiChannelConfig;
import cn.iocoder.yudao.module.ai.enums.channel.AiChannelTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.Jackson3TypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * AI 消息渠道 DO：属于创建它的用户；只用于推送（工作流「渠道消息」节点、定时任务结果），不接收入站消息
 *
 * @author 芋道源码
 */
@TableName(value = "ai_channel", autoResultMap = true)
@KeySequence("ai_channel_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChannelDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 渠道名称，同一用户下唯一
     */
    private String name;
    /**
     * 渠道类型
     *
     * 枚举 {@link AiChannelTypeEnum}；创建后不能修改
     */
    private Integer type;
    /**
     * 凭证配置
     *
     * 实现类与渠道类型对应，见 {@link AiChannelConfig}
     */
    @TableField(typeHandler = Jackson3TypeHandler.class)
    private AiChannelConfig config;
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
     * 备注
     */
    private String remark;

}
