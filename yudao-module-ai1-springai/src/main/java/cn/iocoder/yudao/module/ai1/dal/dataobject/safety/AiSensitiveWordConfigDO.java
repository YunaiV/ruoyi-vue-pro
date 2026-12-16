package cn.iocoder.yudao.module.ai1.dal.dataobject.safety;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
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
     * 替换文本的默认值
     */
    public static final String REPLACEMENT_DEFAULT = "***";

    /**
     * 编号
     */
    @TableId
    private Long id;
    // TODO @AI：字典？
    /**
     * 分类：自由填写的标签，如 涉政合规、商业机密、竞品词
     */
    private String category;
    /**
     * 配置名称，同租户唯一
     */
    private String name;
    /**
     * 描述
     */
    private String description;
    /**
     * 敏感词：已去除首尾空白、去重；匹配时不区分大小写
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
     * 替换文本：命中动作为替换时使用，为空时按 {@link #REPLACEMENT_DEFAULT}
     */
    private String replacement;
    // TODO @AI：“；停用后下拉不再显示，已选用的 Agent 不再过滤”类似这种，是不是不用写噢？agents md 记录下。然后类似的都处理下；
    /**
     * 状态
     *
     * 枚举 {@link CommonStatusEnum}；停用后下拉不再显示，已选用的 Agent 不再过滤
     */
    private Integer status;

}
