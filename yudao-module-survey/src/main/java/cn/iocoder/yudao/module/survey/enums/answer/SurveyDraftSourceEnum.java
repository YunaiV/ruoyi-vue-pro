package cn.iocoder.yudao.module.survey.enums.answer;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 填报表单的预填答案来源枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyDraftSourceEnum implements ArrayValuable<String> {

    DRAFT("draft", "云端暂存草稿"),
    LAST_ANSWER("last_answer", "上次已提交答卷");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyDraftSourceEnum::getSource).toArray(String[]::new);

    /**
     * 来源
     */
    private final String source;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
