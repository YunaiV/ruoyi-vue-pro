package cn.iocoder.yudao.module.exam.controller.admin.bank.vo.document;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Schema(description = "管理后台 - 题库参考资料 Response VO")
@Data
public class ExamBankDocumentRespVO {

    @Schema(description = "编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "题库编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long bankId;
    @Schema(description = "题库名称", example = "消防题库")
    private String bankName;

    @Schema(description = "资料标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "消防安全手册")
    private String title;

    @Schema(description = "附件地址", example = "https://www.iocoder.cn/fire.pdf")
    private String fileUrl;
    @Schema(description = "附件原文件名", example = "消防安全手册.pdf")
    private String fileName;

    @Schema(description = "资料正文；只在查询单条时返回", example = "灭火器应当放置在明显的位置")
    private String content;
    @Schema(description = "正文字数", requiredMode = Schema.RequiredMode.REQUIRED, example = "2048")
    private Integer contentLength;
    @Schema(description = "正文开头的摘要，纯文本", example = "灭火器应当放置在...")
    private String summary;
    @Schema(description = "正文命中关键词的片段列表，纯文本；没有关键词或只命中标题时为空", example = "[\"...检查灭火器的压力...\"]")
    private List<String> snippets;

    @Schema(description = "显示顺序", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer sort;

    @Schema(description = "状态，参见 CommonStatusEnum 枚举", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    private Integer status;

    @Schema(description = "备注", example = "2026 版")
    private String remark;

    @Schema(description = "创建时间", requiredMode = Schema.RequiredMode.REQUIRED)
    private LocalDateTime createTime;

}
