package cn.iocoder.yudao.module.ai1.controller.admin.knowledge.vo.chunk;

import cn.iocoder.yudao.module.ai1.dal.dataobject.knowledge.AiKnowledgeDO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;
import java.util.Map;

@Schema(description = "管理后台 - AI 知识库召回测试 Response VO")
@Data
public class AiKnowledgeChunkSearchRespVO {

    @Schema(description = "本次实际执行的检索模式，参见 AiKnowledgeRetrievalModeEnum 枚举；混合模式单路失败时为成功的那一路", example = "HYBRID")
    private String mode;

    @Schema(description = "是否发生降级", example = "false")
    private Boolean degraded;

    @Schema(description = "降级原因", example = "[\"全文索引不可用，已降级为向量检索\"]")
    private List<String> degradeReasons;

    @Schema(description = "实际生效的参数")
    private Effective effective;

    @Schema(description = "诊断信息")
    private Diagnostics diagnostics;

    @Schema(description = "命中结果")
    private List<Item> list;

    @Schema(description = "实际生效的参数")
    @Data
    public static class Effective {

        @Schema(description = "请求的检索模式：本次覆盖值或库配置，参见 AiKnowledgeRetrievalModeEnum 枚举", example = "HYBRID")
        private String retrievalMode;

        @Schema(description = "检索配置（补全后）")
        private AiKnowledgeDO.SearchConfig searchConfig;

        @Schema(description = "重排模型编号")
        private Long rerankModelId;

    }

    @Schema(description = "诊断信息")
    @Data
    public static class Diagnostics {

        @Schema(description = "向量路命中数")
        private Integer vectorCount;

        @Schema(description = "全文路命中数")
        private Integer keywordCount;

        @Schema(description = "融合后条数")
        private Integer fusedCount;

        @Schema(description = "重排条数")
        private Integer rerankCount;

        @Schema(description = "阶段耗时，毫秒：embeddingAndVector、keyword、fusion、rerank、neighbor、total")
        private Map<String, Long> costMs;

    }

    @Schema(description = "命中结果")
    @Data
    public static class Item {

        @Schema(description = "分段编号")
        private Long chunkId;

        @Schema(description = "文档编号")
        private Long documentId;

        @Schema(description = "文档名称")
        private String documentName;

        @Schema(description = "知识库编号")
        private Long knowledgeId;

        @Schema(description = "文档内排序")
        private Integer sort;

        @Schema(description = "原文段落序号")
        private Integer paragraphIndex;

        @Schema(description = "来源，参见 AiKnowledgeChunkSourceEnum 枚举")
        private Integer source;

        @Schema(description = "分段内容")
        private String content;

        @Schema(description = "内容长度")
        private Integer contentLength;

        @Schema(description = "Token 数")
        private Integer tokens;

        @Schema(description = "最终排序分：重排分 > 融合分 > 向量/全文分")
        private Double score;

        @Schema(description = "向量相似度")
        private Double vectorScore;

        @Schema(description = "向量路名次")
        private Integer vectorRank;

        @Schema(description = "全文（BM25）分")
        private Double keywordScore;

        @Schema(description = "全文路名次")
        private Integer keywordRank;

        @Schema(description = "融合分")
        private Double fusedScore;

        @Schema(description = "重排分")
        private Double rerankScore;

        @Schema(description = "命中路由：VECTOR、KEYWORD、BOTH")
        private String route;

        @Schema(description = "前置邻近分段")
        private List<Neighbor> neighborBefore;

        @Schema(description = "后置邻近分段")
        private List<Neighbor> neighborAfter;

        @Schema(description = "图片证据（命中图片分段时）")
        private List<Image> images;

    }

    @Schema(description = "邻近分段")
    @Data
    public static class Neighbor {

        @Schema(description = "分段编号")
        private Long chunkId;

        @Schema(description = "文档内排序")
        private Integer sort;

        @Schema(description = "内容")
        private String content;

    }

    @Schema(description = "图片证据")
    @Data
    public static class Image {

        @Schema(description = "图片编号")
        private Long id;

        @Schema(description = "临时访问地址")
        private String url;

        @Schema(description = "页码")
        private Integer pageNo;

        @Schema(description = "图注")
        private String caption;

        @Schema(description = "图号")
        private String figureNo;

        @Schema(description = "图题")
        private String figureTitle;

        @Schema(description = "章节")
        private String sectionTitle;

        @Schema(description = "OCR 文本")
        private String ocrText;

    }

}
