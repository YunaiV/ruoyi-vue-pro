package cn.iocoder.yudao.module.exam.controller.admin.question.vo;

import cn.iocoder.yudao.framework.excel.core.annotations.DictFormat;
import cn.iocoder.yudao.framework.excel.core.convert.DictConvert;
import cn.iocoder.yudao.module.exam.dal.dataobject.question.ExamQuestionDO;
import cn.iocoder.yudao.module.exam.enums.DictTypeConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.fesod.sheet.annotation.ExcelIgnoreUnannotated;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 考试试题 Response VO")
@Data
@ExcelIgnoreUnannotated
public class ExamQuestionRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    @ExcelProperty("试题编号")
    private Long id;

    @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long bankId;
    @Schema(description = "题库名称", example = "消防题库")
    @ExcelProperty("所属题库")
    private String bankName;

    @Schema(description = "知识点编号", example = "1024")
    private Long knowledgeId;
    @Schema(description = "知识点名称", example = "灭火器材")
    @ExcelProperty("知识点")
    private String knowledgeName;

    @Schema(description = "题型，参见 ExamQuestionTypeEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @ExcelProperty(value = "题型", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.QUESTION_TYPE)
    private Integer type;

    @Schema(description = "难度，参见 ExamQuestionDifficultyEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @ExcelProperty(value = "难度", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.QUESTION_DIFFICULTY)
    private Integer difficulty;

    @Schema(description = "题干，列表中不返回", example = "火警电话是？")
    private String stem;

    @Schema(description = "题干的纯文本摘要", example = "火警电话是？")
    @ExcelProperty("题干")
    private String stemText;

    @Schema(description = "选项列表，列表中不返回")
    private List<ExamQuestionDO.Option> options;

    @Schema(description = "标准答案，列表中不返回")
    private ExamQuestionDO.StandardAnswer standardAnswer;

    @Schema(description = "判分规则")
    private ExamQuestionDO.ScoreRule scoreRule;

    @Schema(description = "多媒体配置，包含题干音频、视频与听力播放上限")
    private ExamQuestionDO.MediaConfig mediaConfig;

    @Schema(description = "答案解析，列表中不返回", example = "火警电话为 119")
    private String analysis;

    @Schema(description = "是否自动判分", requiredMode = Schema.RequiredMode.REQUIRED, example = "true")
    @ExcelProperty(value = "自动判分", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.BOOLEAN_STRING)
    private Boolean autoMark;

    @Schema(description = "是否允许上传附件", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean allowAttachment;

    @Schema(description = "默认分值", requiredMode = Schema.RequiredMode.REQUIRED, example = "2")
    @ExcelProperty("默认分值")
    private BigDecimal defaultScore;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    @ExcelProperty(value = "状态", converter = DictConvert.class)
    @DictFormat(DictTypeConstants.COMMON_STATUS)
    private Integer status;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
