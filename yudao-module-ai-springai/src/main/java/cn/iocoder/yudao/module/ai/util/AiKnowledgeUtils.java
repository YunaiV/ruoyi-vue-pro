package cn.iocoder.yudao.module.ai.util;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupActionEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeDedupStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeFusionStrategyEnum;
import cn.iocoder.yudao.module.ai.enums.knowledge.AiKnowledgeParseEngineEnum;

/**
 * AI 知识库工具类：检索、解析、去重配置的合并与缺省值，文档的文件名
 *
 * 后端需要缺省值：配置字段可选、可空，召回测试的覆盖参数全部可空，Agent 检索直接读库配置
 *
 * @author 芋道源码
 */
public class AiKnowledgeUtils {

    /**
     * 默认的召回数量
     */
    public static final int DEFAULT_TOP_K = 5;
    /**
     * 默认的相似度阈值
     */
    public static final double DEFAULT_SIMILARITY_THRESHOLD = 0D;
    /**
     * 默认的相邻分段数量
     */
    public static final int DEFAULT_NEIGHBOR_CHUNK_COUNT = 0;
    /**
     * 默认的 RRF 融合参数 k
     */
    public static final int DEFAULT_RRF_K = 60;
    /**
     * 默认的向量检索权重
     */
    public static final double DEFAULT_DENSE_WEIGHT = 0.5D;

    // ========== 检索配置 ==========

    /**
     * 用 override 中非空的字段覆盖 base，返回新对象（不修改入参）；false、0 视为有效值，只有 null 不覆盖
     */
    public static AiKnowledgeDO.SearchConfig mergeSearchConfig(AiKnowledgeDO.SearchConfig base,
                                                               AiKnowledgeDO.SearchConfig override) {
        AiKnowledgeDO.SearchConfig result = new AiKnowledgeDO.SearchConfig();
        if (base != null) {
            BeanUtil.copyProperties(base, result);
        }
        if (override != null) {
            BeanUtil.copyProperties(override, result, CopyOptions.create().ignoreNullValue());
        }
        return result;
    }

    /**
     * 补全检索配置的缺省值，返回新对象；召回候选数、重排候选数保持为空，由检索时按 Top K 推导
     */
    public static AiKnowledgeDO.SearchConfig fillSearchConfig(AiKnowledgeDO.SearchConfig config) {
        AiKnowledgeDO.SearchConfig result = mergeSearchConfig(config, null);
        return result.setTopK(ObjUtil.defaultIfNull(result.getTopK(), DEFAULT_TOP_K))
                .setSimilarityThreshold(ObjUtil.defaultIfNull(result.getSimilarityThreshold(), DEFAULT_SIMILARITY_THRESHOLD))
                .setNeighborChunkCount(ObjUtil.defaultIfNull(result.getNeighborChunkCount(), DEFAULT_NEIGHBOR_CHUNK_COUNT))
                .setFusionStrategy(ObjUtil.defaultIfNull(result.getFusionStrategy(), AiKnowledgeFusionStrategyEnum.RRF.getValue()))
                .setRrfK(ObjUtil.defaultIfNull(result.getRrfK(), DEFAULT_RRF_K))
                .setDenseWeight(ObjUtil.defaultIfNull(result.getDenseWeight(), DEFAULT_DENSE_WEIGHT));
    }

    // ========== 解析配置 ==========

    /**
     * 解析引擎，空值按内置解析
     */
    public static int getParseEngine(AiKnowledgeDO.ParseConfig config) {
        return config != null && config.getEngine() != null ? config.getEngine()
                : AiKnowledgeParseEngineEnum.BUILTIN.getValue();
    }

    /**
     * 补全解析配置的缺省值，返回新对象：BUILTIN 不支持扫描页 OCR、表格结构识别，为 false；DOCLING 缺省 true；
     * 提取图片缺省 true，图片文字识别缺省 false
     */
    public static AiKnowledgeDO.ParseConfig fillParseConfig(AiKnowledgeDO.ParseConfig config) {
        AiKnowledgeDO.ParseConfig source = ObjUtil.defaultIfNull(config, new AiKnowledgeDO.ParseConfig());
        AiKnowledgeDO.ParseConfig result = new AiKnowledgeDO.ParseConfig().setEngine(getParseEngine(source))
                .setImageExtractEnabled(ObjUtil.defaultIfNull(source.getImageExtractEnabled(), Boolean.TRUE))
                .setImageOcrEnabled(ObjUtil.defaultIfNull(source.getImageOcrEnabled(), Boolean.FALSE));
        if (AiKnowledgeParseEngineEnum.DOCLING.getValue().equals(result.getEngine())) {
            result.setOcrEnabled(ObjUtil.defaultIfNull(source.getOcrEnabled(), Boolean.TRUE))
                    .setTableStructureEnabled(ObjUtil.defaultIfNull(source.getTableStructureEnabled(), Boolean.TRUE));
        } else {
            result.setOcrEnabled(false).setTableStructureEnabled(false);
        }
        return result;
    }

    // ========== 去重配置 ==========

    /**
     * 去重策略，空值按内容
     */
    public static int getDedupStrategy(AiKnowledgeDO.DedupConfig config) {
        return config != null && config.getStrategy() != null ? config.getStrategy()
                : AiKnowledgeDedupStrategyEnum.BY_CONTENT.getValue();
    }

    /**
     * 冲突动作，空值按拒绝
     */
    public static int getDedupAction(AiKnowledgeDO.DedupConfig config) {
        return config != null && config.getAction() != null ? config.getAction()
                : AiKnowledgeDedupActionEnum.REJECT.getValue();
    }

    /**
     * 补全去重配置的缺省值，返回新对象：按内容去重 + 拒绝
     */
    public static AiKnowledgeDO.DedupConfig fillDedupConfig(AiKnowledgeDO.DedupConfig config) {
        return new AiKnowledgeDO.DedupConfig().setStrategy(getDedupStrategy(config)).setAction(getDedupAction(config));
    }

    // ========== 文档 ==========

    /**
     * 获得文档的文件名，保证带扩展名（Docling 与内置提图都按扩展名判断类型）：优先文档名，其次 URL 路径，最后 fileType
     *
     * @param document 文档
     * @return 文件名
     */
    public static String getDocumentFileName(AiKnowledgeDocumentDO document) {
        String name = StrUtil.blankToDefault(document.getName(), "document");
        if (StrUtil.isNotBlank(FileUtil.extName(name))) {
            return name;
        }
        String extension = ObjUtil.defaultIfNull(AiDocumentUtils.getFileType(null, document.getUrl()), document.getFileType());
        return StrUtil.isNotBlank(extension) ? name + "." + extension : name;
    }

}
