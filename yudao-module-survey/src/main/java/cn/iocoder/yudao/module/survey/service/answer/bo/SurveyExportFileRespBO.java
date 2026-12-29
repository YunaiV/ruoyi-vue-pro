package cn.iocoder.yudao.module.survey.service.answer.bo;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.io.File;

/**
 * 导出结果文件，由调用方输出后删除
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class SurveyExportFileRespBO {

    /**
     * 临时文件
     */
    private File file;
    /**
     * 下载文件名
     */
    private String filename;

}
