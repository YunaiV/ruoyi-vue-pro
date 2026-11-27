package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.knowledge.AiKnowledgeDocumentImageDO;
import cn.iocoder.yudao.module.ai.dal.mysql.knowledge.AiKnowledgeDocumentImageMapper;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrModel;
import cn.iocoder.yudao.module.ai.framework.ai.core.ocr.OcrPrompt;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeImageChunkBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeParsedImageBO;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.util.FileTypeUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.content.Media;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * AI 知识库文档图片 Service 实现类
 *
 * 图片本体通过 {@link FileApi} 存入文件服务。
 * 保存和 OCR 都是长耗时的远程调用，不开事务：文件上传成功后逐条插入，失败的图片跳过。
 *
 * @author 芋道源码
 */
@Service
@Slf4j
public class AiKnowledgeDocumentImageServiceImpl implements AiKnowledgeDocumentImageService {

    /**
     * 图片派生分段内容的最大长度（字符）
     */
    static final int IMAGE_CHUNK_MAX_LENGTH = 1000;
    /**
     * 文件服务中的目录
     */
    // TODO @AI：不用专属目录。其它类似的，也记得删除掉噢；
    private static final String FILE_DIRECTORY = "ai/knowledge-image";
    // TODO @AI：jdk8 兼容性
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/png", "png", "image/jpeg", "jpg", "image/gif", "gif", "image/webp", "webp",
            "image/bmp", "bmp", "image/tiff", "tiff");

    @Resource
    private AiKnowledgeDocumentImageMapper imageMapper;

    @Resource
    private AiModelService modelService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private FileApi fileApi;

    @Override
    public List<AiKnowledgeDocumentImageDO> saveImages(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document,
                                                       List<AiKnowledgeParsedImageBO> images) {
        // 1. 先清理旧图：重新解析时以本次结果为准
        deleteByDocumentId(document.getId());
        if (CollUtil.isEmpty(images) || !isImageExtractEnabled(knowledge)) {
            return new ArrayList<>();
        }

        // 2.1 上传并构造记录
        YudaoAiProperties.Knowledge.Image limit = aiProperties.getKnowledge().getImage();
        // TODO @AI： limit.getMaxCount()、limit.getMaxBytes() 自己 validator 下，必须非空；
        int maxCount = limit.getMaxCount() != null && limit.getMaxCount() > 0 ? limit.getMaxCount() : 100;
        long maxBytes = limit.getMaxBytes() != null && limit.getMaxBytes() > 0 ? limit.getMaxBytes() : 10L * 1024 * 1024;
        List<AiKnowledgeParsedImageBO> sorted = new ArrayList<>(images);
        sorted.sort(Comparator.comparing(image -> image.getSort() != null ? image.getSort() : Integer.MAX_VALUE));
        List<AiKnowledgeDocumentImageDO> result = new ArrayList<>();
        int sort = 0;
        for (AiKnowledgeParsedImageBO image : sorted) {
            if (result.size() >= maxCount) {
                break;
            }
            String url = resolveUrl(document, image, sort + 1, maxBytes);
            if (url == null) {
                continue;
            }
            // TODO @AI：StrUtil.trimToNull( 不需要把，有点过度了；
            result.add(new AiKnowledgeDocumentImageDO().setKnowledgeId(document.getKnowledgeId())
                    .setDocumentId(document.getId()).setSort(++sort).setPageNo(image.getPageNo())
                    .setCaption(StrUtil.trimToNull(image.getCaption())).setFigureNo(StrUtil.trimToNull(image.getFigureNo()))
                    .setFigureTitle(StrUtil.trimToNull(image.getFigureTitle()))
                    .setSectionTitle(StrUtil.trimToNull(image.getSectionTitle())).setUrl(url));
        }
        // 2.2 入库
        // TODO @AI：CollectionUtils 噢；
        if (!result.isEmpty()) {
            imageMapper.insertBatch(result);
        }
        return result;
    }

    /**
     * 得到图片访问地址：校验后上传到文件服务；外链图片先下载再上传归档，保持统一。返回 null 表示跳过
     */
    // TODO @AI：方法内注释；
    private String resolveUrl(AiKnowledgeDocumentDO document, AiKnowledgeParsedImageBO image, int sort, long maxBytes) {
        byte[] bytes = image.getBytes();
        String declaredMimeType = image.getMimeType();
        if (ArrayUtil.isEmpty(bytes)) {
            String url = StrUtil.trimToNull(image.getUrl());
            if (url == null) {
                return null;
            }
            try {
                bytes = HttpUtil.downloadBytes(url);
            } catch (Exception ex) {
                log.warn("[saveImages][documentId({}) url({}) 第 {} 张外链图片下载失败，已跳过]",
                        document.getId(), url, sort, ex);
                return null;
            }
            if (ArrayUtil.isEmpty(bytes)) {
                return null;
            }
            declaredMimeType = null;
        }
        if (bytes.length > maxBytes) {
            log.warn("[saveImages][documentId({}) 第 {} 张图片 {} 字节超过上限 {}，已跳过]",
                    document.getId(), sort, bytes.length, maxBytes);
            return null;
        }
        String mimeType = StrUtil.isNotBlank(declaredMimeType) ? declaredMimeType.toLowerCase(Locale.ROOT)
                : FileTypeUtils.getMineType(bytes);
        // TODO @AI:hutool 里，有不需要 ！的 notstartwith 这样的方法么？
        if (!StrUtil.startWith(mimeType, "image/")) {
            mimeType = FileTypeUtils.getMineType(bytes);
        }
        if (!StrUtil.startWith(mimeType, "image/")) {
            log.warn("[saveImages][documentId({}) 第 {} 张不是图片内容，已跳过]", document.getId(), sort);
            return null;
        }
        String extension = EXTENSIONS.getOrDefault(mimeType, "png");
        try {
            return fileApi.createFile(bytes, "doc" + document.getId() + "-" + sort + "." + extension,
                    FILE_DIRECTORY, mimeType);
        } catch (Exception ex) {
            log.warn("[saveImages][documentId({}) 第 {} 张上传失败: {}]", document.getId(), sort, ex.getMessage());
            return null;
        }
    }

    // TODO @AI：方法注释i
    private static boolean isImageExtractEnabled(AiKnowledgeDO knowledge) {
        AiKnowledgeDO.ParseConfig parseConfig = knowledge != null ? knowledge.getParseConfig() : null;
        return parseConfig == null || !Boolean.FALSE.equals(parseConfig.getImageExtractEnabled());
    }

    // ========== 图片派生分段 ==========

    @Override
    // TODO @AI：方法内注释；
    public List<AiKnowledgeImageChunkBO> buildImageChunks(AiKnowledgeDO knowledge,
                                                          List<AiKnowledgeDocumentImageDO> images) {
        List<AiKnowledgeImageChunkBO> result = new ArrayList<>();
        if (CollUtil.isEmpty(images)) {
            return result;
        }
        OcrModel ocrModel = isImageOcrEnabled(knowledge) ? getOcrModelQuietly(knowledge.getOcrModelId()) : null;
        for (AiKnowledgeDocumentImageDO image : images) {
            if (ocrModel != null && image.getOcrText() == null) {
                recognize(ocrModel, image);
            }
            String content = buildChunkContent(image);
            if (StrUtil.isNotBlank(content)) {
                result.add(new AiKnowledgeImageChunkBO().setImageId(image.getId()).setContent(content));
            }
        }
        return result;
    }

    // TODO @AI：方法注释i
    private static boolean isImageOcrEnabled(AiKnowledgeDO knowledge) {
        return knowledge != null && knowledge.getOcrModelId() != null && knowledge.getParseConfig() != null
                && Boolean.TRUE.equals(knowledge.getParseConfig().getImageOcrEnabled());
    }

    // TODO @AI：方法注释i
    private OcrModel getOcrModelQuietly(Long modelId) {
        try {
            return modelService.getOcrModel(modelId);
        } catch (Exception ex) {
            log.warn("[buildImageChunks][OCR 模型({}) 不可用，仅使用图注: {}]", modelId, ex.getMessage());
            return null;
        }
    }

    // TODO @AI：方法注释i；是不是也要 有 Quietly 噢？
    private void recognize(OcrModel ocrModel, AiKnowledgeDocumentImageDO image) {
        try {
            byte[] bytes = HttpUtil.downloadBytes(image.getUrl());
            String mimeType = FileTypeUtils.getMineType(bytes);
            String text = ocrModel.call(new OcrPrompt(new Media(MimeType.valueOf(mimeType),
                    new ByteArrayResource(bytes)))).getResult().getOutput();
            image.setOcrText(StrUtil.trim(text)); // 无文字时为空串，表示已识别过
            imageMapper.updateById(new AiKnowledgeDocumentImageDO().setId(image.getId()).setOcrText(image.getOcrText()));
        } catch (Exception ex) {
            log.warn("[recognize][imageId({}) OCR 失败: {}]", image.getId(), ex.getMessage());
        }
    }

    /**
     * 拼接派生分段内容：图注（缺省用图号 + 图题）、章节、OCR 文本；已包含在前面内容中的部分不重复
     */
    // TODO @AI：方法内注释；
    // TODO @AI：一些冗余的 StrUtil.trimToNull( 去掉。过度防御行了；
    static String buildChunkContent(AiKnowledgeDocumentImageDO image) {
        List<String> parts = new ArrayList<>();
        String caption = StrUtil.trimToNull(image.getCaption());
        String label = caption;
        if (label == null) {
            label = StrUtil.trimToNull(StrUtil.join(" ", StrUtil.trimToEmpty(image.getFigureNo()),
                    StrUtil.trimToEmpty(image.getFigureTitle())));
        }
        if (label != null) {
            parts.add(label);
        }
        String section = StrUtil.trimToNull(image.getSectionTitle());
        if (section != null) {
            parts.add("章节：" + section);
        }
        String ocr = StrUtil.trimToNull(image.getOcrText());
        if (ocr != null && (label == null || !StrUtil.contains(label, ocr))) {
            parts.add(ocr);
        }
        String content = String.join("\n", parts);
        return content.length() > IMAGE_CHUNK_MAX_LENGTH ? content.substring(0, IMAGE_CHUNK_MAX_LENGTH) : content;
    }

    @Override
    public void bindChunk(Long imageId, Long chunkId) {
        imageMapper.updateById(new AiKnowledgeDocumentImageDO().setId(imageId).setChunkId(chunkId));
    }

    @Override
    public void clearChunk(Collection<Long> chunkIds) {
        imageMapper.clearChunkIdByChunkIds(chunkIds);
    }

    // ========== 删除 ==========

    @Override
    public void deleteByDocumentId(Long documentId) {
        imageMapper.deleteByDocumentId(documentId);
    }

    @Override
    public void deleteByKnowledgeId(Long knowledgeId) {
        imageMapper.deleteByKnowledgeId(knowledgeId);
    }

    // ========== 查询 ==========

    @Override
    public AiKnowledgeDocumentImageDO getImage(Long id) {
        return imageMapper.selectById(id);
    }

    @Override
    public List<AiKnowledgeDocumentImageDO> getImageListByDocumentId(Long documentId) {
        return imageMapper.selectListByDocumentId(documentId);
    }

    @Override
    public List<AiKnowledgeDocumentImageDO> getImageListByChunkIds(Collection<Long> chunkIds) {
        return imageMapper.selectListByChunkIds(chunkIds);
    }

    @Override
    public int countByDocumentId(Long documentId) {
        return imageMapper.selectCountByDocumentId(documentId).intValue();
    }

}
