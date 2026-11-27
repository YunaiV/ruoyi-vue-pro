package cn.iocoder.yudao.module.ai.controller.admin.knowledge.vo.document;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - AI 知识库文档导入预览 Response VO")
@Data
public class AiKnowledgeDocumentImportPreviewRespVO {

    // TODO @AI：感觉已经有枚举了？
    /**
     * 正常导入
     */
    public static final int RESULT_IMPORT = 0;
    /**
     * 拒绝：整批不能提交
     */
    public static final int RESULT_REJECT = 1;
    /**
     * 跳过
     */
    public static final int RESULT_SKIP = 2;
    /**
     * 覆盖旧文档
     */
    public static final int RESULT_OVERWRITE = 3;
    /**
     * 不导入：覆盖有歧义、旧文档处理中、批内重复
     */
    public static final int RESULT_CONFLICT = 4;

    // TODO @AI：感觉已经有枚举了？
    /**
     * 按文件名重复
     */
    public static final String DUPLICATE_TYPE_NAME = "NAME";
    /**
     * 按内容重复
     */
    public static final String DUPLICATE_TYPE_CONTENT = "CONTENT";
    /**
     * 文件名和内容均重复
     */
    public static final String DUPLICATE_TYPE_NAME_AND_CONTENT = "NAME_AND_CONTENT";
    /**
     * 与本批其他文件重复
     */
    public static final String DUPLICATE_TYPE_BATCH = "BATCH";

    @Schema(description = "文档名称", example = "三方登陆")
    private String name;

    @Schema(description = "文档 URL", example = "https://doc.iocoder.cn")
    private String url;

    @Schema(description = "处理结果：0 正常导入、1 拒绝、2 跳过、3 覆盖、4 不导入", requiredMode = Schema.RequiredMode.REQUIRED, example = "0")
    // TODO @AI：如果没有枚举，搞个枚举？
    private Integer result;

    @Schema(description = "是否重复", requiredMode = Schema.RequiredMode.REQUIRED, example = "false")
    private Boolean duplicated;

    @Schema(description = "重复类型：NAME、CONTENT、NAME_AND_CONTENT、BATCH", example = "NAME")
    private String duplicateType;

    @Schema(description = "命中的已有文档编号", example = "1024")
    private Long matchedDocumentId;

    @Schema(description = "命中的已有文档名称", example = "三方登陆")
    private String matchedDocumentName;

    @Schema(description = "解析文本的 SHA-256", example = "e3b0c442...")
    private String contentHash;

    @Schema(description = "预解析失败的原因；失败时不影响提交，提交后该文档会标记为处理失败", example = "文档加载失败!")
    private String parseError;

    @Schema(description = "面向用户的提示", requiredMode = Schema.RequiredMode.REQUIRED, example = "文件名与已有文档重复，将被跳过")
    private String message;

}
