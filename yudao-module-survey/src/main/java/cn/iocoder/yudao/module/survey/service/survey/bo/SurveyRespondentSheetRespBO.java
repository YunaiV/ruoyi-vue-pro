package cn.iocoder.yudao.module.survey.service.survey.bo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 填报对象的动态列表格
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class SurveyRespondentSheetRespBO {

    /**
     * 表头，每列一个单元素列表
     */
    private List<List<String>> heads;
    /**
     * 数据行
     */
    private List<List<Object>> rows;

}
