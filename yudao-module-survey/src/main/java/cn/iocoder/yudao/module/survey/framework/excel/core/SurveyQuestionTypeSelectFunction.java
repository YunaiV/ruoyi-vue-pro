package cn.iocoder.yudao.module.survey.framework.excel.core;

import cn.iocoder.yudao.framework.excel.core.function.ExcelColumnSelectFunction;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.util.SurveyContentUtils;
import org.springframework.stereotype.Component;

import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 导入题目模板的题型下拉数据源
 *
 * @author 芋道源码
 */
@Component
public class SurveyQuestionTypeSelectFunction implements ExcelColumnSelectFunction {

    /**
     * 下拉数据源的名称，供导入模板的 Excel 列引用
     */
    public static final String NAME = "getSurveyQuestionTypeNameList";

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public List<String> getOptions() {
        return convertList(SurveyContentUtils.QUESTION_BUILD_TYPES, SurveyQuestionTypeEnum::getName);
    }

}
