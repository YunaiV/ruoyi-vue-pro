package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.document;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - AI 知识库文档批量创建 Response VO")
@Data
public class AiKnowledgeDocumentCreateListRespVO {

    @Schema(description = "实际创建的文档编号（含覆盖创建的新文档）", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Long> ids;

    @Schema(description = "逐个文件的处理结果，与请求顺序一致", requiredMode = Schema.RequiredMode.REQUIRED)
    private List<Item> items;

    @Schema(description = "文件处理结果")
    @Data
    public static class Item {

        @Schema(description = "文档名称", example = "三方登陆")
        private String name;

        @Schema(description = "结果，参见 AiKnowledgeDocumentImportResultEnum 枚举", example = "0")
        private Integer result;

        @Schema(description = "文档编号；跳过或不导入时为空", example = "1024")
        private Long documentId;

        @Schema(description = "提示", example = "已导入")
        private String message;

        @Schema(description = "是否与导入预览时的预期不一致（处理结果、命中的文档或知识库去重设置已变化）；true 时该文件未导入，需重新预览确认", example = "false")
        private Boolean changed;

    }

}
