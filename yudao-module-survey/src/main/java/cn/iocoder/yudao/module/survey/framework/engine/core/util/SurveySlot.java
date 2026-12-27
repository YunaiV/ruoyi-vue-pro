package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.iocoder.yudao.module.survey.enums.survey.SurveyOptionQuotaTypeEnum;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 名额槽位，由题目 Key 与名额项 Key 唯一确定
 *
 * @author 芋道源码
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SurveySlot {

    /**
     * 题目 Key
     */
    private String questionKey;
    /**
     * 类型，枚举 {@link SurveyOptionQuotaTypeEnum}
     */
    private Integer type;
    /**
     * 名额项 Key，格式见 {@link SurveySlotKeyUtils}
     */
    private String itemKey;

}
