package cn.iocoder.yudao.module.survey.service.answer.bo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 动态表头的 Excel 导出内容
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class SurveyExportExcelRespBO {

    /**
     * 下载文件名
     */
    private String filename;
    /**
     * 多级表头，每个元素为一列
     */
    private List<List<String>> heads;
    /**
     * 数据行
     */
    private List<List<Object>> rows;

}
