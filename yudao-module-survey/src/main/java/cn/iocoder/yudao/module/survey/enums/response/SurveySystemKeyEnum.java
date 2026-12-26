package cn.iocoder.yudao.module.survey.enums.response;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷系统键枚举，与题目 Key 共用投影表的 question_key 列，以 $ 开头区分
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveySystemKeyEnum implements ArrayValuable<String> {

    CHANNEL("$channel", "渠道"),
    DEVICE("$device", "设备"),
    DEPT("$dept", "部门"),
    QUALITY("$quality", "质量标记"),
    DURATION("$duration", "作答时长"),
    TOTAL("$total", "测评总分"),
    DIM("$dim", "测评维度"),
    LEVEL("$level", "测评等级"); // 只用作交叉分析的轴编码，投影在 $total 的 level 列

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveySystemKeyEnum::getKey).toArray(String[]::new);

    /**
     * 键
     */
    private final String key;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static SurveySystemKeyEnum of(String key) {
        return ArrayUtil.firstMatch(item -> item.getKey().equals(key), values());
    }

}
