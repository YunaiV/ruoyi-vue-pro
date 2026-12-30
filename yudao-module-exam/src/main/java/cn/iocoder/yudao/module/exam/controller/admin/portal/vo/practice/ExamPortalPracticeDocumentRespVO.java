package cn.iocoder.yudao.module.exam.controller.admin.portal.vo.practice;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 考试中心的题库参考资料 Response VO")
@Data
public class ExamPortalPracticeDocumentRespVO {

    @Schema(description = "资料编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1024")
    private Long id;

    @Schema(description = "资料标题", requiredMode = Schema.RequiredMode.REQUIRED, example = "消防安全手册")
    private String title;

    @Schema(description = "附件地址", example = "https://www.iocoder.cn/fire.pdf")
    private String fileUrl;
    @Schema(description = "附件原文件名", example = "消防安全手册.pdf")
    private String fileName;

    @Schema(description = "资料正文", example = "灭火器应当放置在明显的位置")
    private String content;
    @Schema(description = "正文开头的摘要，纯文本", example = "灭火器应当放置在...")
    private String summary;
    @Schema(description = "正文命中关键词的片段列表，纯文本；没有关键词或只命中标题时为空", example = "[\"...检查灭火器的压力...\"]")
    private List<String> snippets;

}
