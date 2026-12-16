package cn.iocoder.yudao.module.ai1.dal.dataobject.safety;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.ai1.enums.DictTypeConstants;
import cn.iocoder.yudao.module.ai1.enums.safety.AiSensitiveWordActionEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * AI 敏感词配置 DO：管理员维护的一套词库，Agent 通过 sensitive_word_config_id 选用
 *
 * @author 芋道源码
 */
@TableName(value = "ai1_sensitive_word_config", autoResultMap = true)
@KeySequence("ai1_sensitive_word_config_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiSensitiveWordConfigDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 分类
     *
     * 字典 {@link DictTypeConstants#AI_SENSITIVE_WORD_CATEGORY}
     */
    private Integer category;
    /**
     * 配置名称，同租户唯一
     */
    private String name;
    /**
     * 描述
     */
    private String description;
    /**
     * 敏感词：已去重；匹配时忽略大小写、全半角、繁简体
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<String> words;
    /**
     * 命中动作
     *
     * 枚举 {@link AiSensitiveWordActionEnum}
     */
    private Integer action;
    /**
     * 替换文本：命中动作为替换时必填
     */
    private String replacement;
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}
     */
    private Integer status;

}
