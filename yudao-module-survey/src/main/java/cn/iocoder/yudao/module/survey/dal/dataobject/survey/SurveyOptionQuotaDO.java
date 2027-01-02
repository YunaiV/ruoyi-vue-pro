package cn.iocoder.yudao.module.survey.dal.dataobject.survey;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuotaFullStrategyEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * 问卷名额配额 DO
 *
 * @author 芋道源码
 */
@TableName("survey_option_quota")
@KeySequence("survey_option_quota_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SurveyOptionQuotaDO extends TenantBaseDO {

    /**
     * {@link #questionKey} 的最大长度
     */
    public static final Integer QUESTION_KEY_MAX_LENGTH = 32;

    /**
     * 配额编号
     */
    @TableId
    private Long id;
    /**
     * 问卷编号
     *
     * 关联 {@link SurveyDO#getId()}
     */
    private Long surveyId;
    /**
     * 题目 Key；{@link SurveyOptionQuotaTypeEnum#CROSS} 时，为 questionKeyA|questionKeyB，按创建时的题目顺序
     */
    private String questionKey;
    /**
     * 配额类型
     *
     * 枚举 {@link SurveyOptionQuotaTypeEnum}
     */
    private Integer type;
    // TODO DONE @AI：应该注释的时候，矩阵格为 rowKey:colKey；预约时段为 yyyyMMdd:HHmm-HHmm，对应的枚举值，然后对应的值，不然看不太懂；已按 SurveyOptionQuotaTypeEnum 各枚举值逐项对应
    /**
     * 限额项 Key，根据不同 type 进行对应：
     *
     * 1. {@link SurveyOptionQuotaTypeEnum#OPTION} 时，为 optionKey
     * 2. {@link SurveyOptionQuotaTypeEnum#MATRIX} 时，为 rowKey:colKey
     * 3. {@link SurveyOptionQuotaTypeEnum#BOOKING} 时，为 yyyyMMdd:HHmm-HHmm
     * 4. {@link SurveyOptionQuotaTypeEnum#CROSS} 时，为 optionKeyA|optionKeyB，与 questionKey 中的题目依次对应
     */
    private String itemKey;
    /**
     * 名额上限
     */
    private Integer limitCount;
    /**
     * 已占用数
     */
    private Integer usedCount;
    /**
     * 满额策略
     *
     * 枚举 {@link SurveyQuotaFullStrategyEnum}
     */
    private Integer fullStrategy;

}
