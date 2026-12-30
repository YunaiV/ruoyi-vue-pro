package cn.iocoder.yudao.module.survey.controller.admin.answer.vo;

import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerExportFormatEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 答卷导出 Request VO")
@Data
public class SurveyAnswerExportReqVO extends SurveyAnswerPageReqVO {

    @Schema(description = "导出格式，参见 SurveyAnswerExportFormatEnum 枚举；默认 excel", example = "excel")
    @InEnum(value = SurveyAnswerExportFormatEnum.class, message = "导出格式必须是 {value}")
    private String format = SurveyAnswerExportFormatEnum.EXCEL.getFormat();

    @Schema(description = "答卷编号列表；为空时按筛选条件导出全部，非空时忽略筛选条件")
    @Size(max = 500, message = "单次最多导出 500 份答卷")
    private List<Long> ids;

    @Schema(description = "导出列；固定列如 $id、$status，题目列为题目 Key；为空时导出全部列")
    private List<String> columns;

    @Schema(description = "多选题是否按选项展开为 0、1 列，默认否", example = "false")
    private Boolean expandMultiple;

    @Schema(description = "是否按选项分值导出，默认否；分值取自测评配置，没有分值的选项导出文案", example = "false")
    private Boolean exportScore = false;

    @Schema(description = "附件命名模板；为空时使用默认命名", example = "{serialNo}/{questionTitle}_{sourceName}")
    @Size(max = 120, message = "附件命名模板不能超过 120 个字符")
    private String attachmentNameTemplate;

}
