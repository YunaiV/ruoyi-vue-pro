package cn.iocoder.yudao.module.ai.service.knowledge;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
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
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeImageChunkRespBO;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.util.FileTypeUtils;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import javax.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.content.Media;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeType;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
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
@Validated
@Slf4j
public class AiKnowledgeDocumentImageServiceImpl implements AiKnowledgeDocumentImageService {

    /**
     * 图片派生分段内容的最大长度（字符）
     */
    static final int IMAGE_CHUNK_MAX_LENGTH = 1000;
    /**
     * 图片 MIME 类型 → 文件扩展名
     */
    // TODO @AI：弄到  fileutils 是不是更好噢。简化下？
    private static final Map<String, String> EXTENSIONS = MapUtil.<String, String>builder()
            .put("image/png", "png").put("image/jpeg", "jpg").put("image/gif", "gif").put("image/webp", "webp")
            .put("image/bmp", "bmp").put("image/tiff", "tiff").build();

    @Resource
    private AiKnowledgeDocumentImageMapper imageMapper;

    @Resource
    private AiModelService modelService;

    @Resource
    private FileApi fileApi;

    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public List<AiKnowledgeDocumentImageDO> saveKnowledgeDocumentImageList(AiKnowledgeDO knowledge, AiKnowledgeDocumentDO document,
                                                       List<AiKnowledgeDocumentParseRespBO.Image> images) {
        // 1. 先清理旧图：重新解析时以本次结果为准
        deleteKnowledgeDocumentImageByDocumentId(document.getId());
        if (CollUtil.isEmpty(images) || !isImageExtractEnabled(knowledge)) {
            return new ArrayList<>();
        }

        // 2.1 上传并构造记录
        YudaoAiProperties.Knowledge.Image limit = aiProperties.getKnowledge().getImage();
        List<AiKnowledgeDocumentParseRespBO.Image> sorted = new ArrayList<>(images);
        sorted.sort(Comparator.comparing(image -> image.getSort() != null ? image.getSort() : Integer.MAX_VALUE));
        List<AiKnowledgeDocumentImageDO> result = new ArrayList<>();
        int sort = 0;
        for (AiKnowledgeDocumentParseRespBO.Image image : sorted) {
            if (result.size() >= limit.getMaxCount()) {
                break;
            }
            String url = resolveUrl(document, image, sort + 1, limit.getMaxBytes());
            if (url == null) {
                continue;
            }
            result.add(new AiKnowledgeDocumentImageDO().setKnowledgeId(document.getKnowledgeId())
                    .setDocumentId(document.getId()).setSort(++sort).setPageNo(image.getPageNo())
                    .setCaption(image.getCaption()).setFigureNo(image.getFigureNo())
                    .setFigureTitle(image.getFigureTitle()).setSectionTitle(image.getSectionTitle()).setUrl(url));
        }
        // 2.2 入库
        if (CollUtil.isNotEmpty(result)) {
            imageMapper.insertBatch(result);
        }
        return result;
    }

    /**
     * 得到图片访问地址：校验后上传到文件服务；外链图片先下载再上传归档，保持统一。返回 null 表示跳过
     */
    private String resolveUrl(AiKnowledgeDocumentDO document, AiKnowledgeDocumentParseRespBO.Image image, int sort, long maxBytes) {
        // 1. 图片内容：解析器没有给出内容时，按外链下载
        byte[] bytes = image.getBytes();
        String declaredMimeType = image.getMimeType();
        if (ArrayUtil.isEmpty(bytes)) {
            String url = image.getUrl();
            if (StrUtil.isBlank(url)) {
                return null;
            }
            try {
                bytes = HttpUtil.downloadBytes(url);
            } catch (Exception ex) {
                log.warn("[saveKnowledgeDocumentImageList][documentId({}) url({}) 第({}) 张外链图片下载失败，已跳过]",
                        document.getId(), url, sort, ex);
                return null;
            }
            if (ArrayUtil.isEmpty(bytes)) {
                return null;
            }
            declaredMimeType = null; // 外链图片的类型以实际内容为准
        }
        // 2. 校验大小
        if (bytes.length > maxBytes) {
            log.warn("[saveKnowledgeDocumentImageList][documentId({}) 第({}) 张图片字节数({}) 超过上限({})，已跳过]",
                    document.getId(), sort, bytes.length, maxBytes);
            return null;
        }
        // 3. 校验类型：声明的类型不是图片时，按实际内容再判断一次
        String mimeType = StrUtil.isNotBlank(declaredMimeType) ? declaredMimeType.toLowerCase(Locale.ROOT)
                : FileTypeUtils.getMineType(bytes);
        if (!StrUtil.startWith(mimeType, "image/")) {
            mimeType = FileTypeUtils.getMineType(bytes);
        }
        if (!StrUtil.startWith(mimeType, "image/")) {
            log.warn("[saveKnowledgeDocumentImageList][documentId({}) 第({}) 张不是图片内容，已跳过]", document.getId(), sort);
            return null;
        }
        // 4. 上传到文件服务的默认目录
        String extension = EXTENSIONS.getOrDefault(mimeType, "png");
        try {
            return fileApi.createFile(bytes, "doc" + document.getId() + "-" + sort + "." + extension,
                    null, mimeType);
        } catch (Exception ex) {
            log.warn("[saveKnowledgeDocumentImageList][documentId({}) 第({}) 张上传失败，原因({})]", document.getId(), sort, ex.getMessage());
            return null;
        }
    }

    /**
     * 是否提取图片：解析配置里没有关闭就提取
     */
    private static boolean isImageExtractEnabled(AiKnowledgeDO knowledge) {
        AiKnowledgeDO.ParseConfig parseConfig = knowledge != null ? knowledge.getParseConfig() : null;
        return parseConfig == null || !Boolean.FALSE.equals(parseConfig.getImageExtractEnabled());
    }

    // ========== 图片派生分段 ==========

    @Override
    public List<AiKnowledgeImageChunkRespBO> buildKnowledgeDocumentImageChunkList(AiKnowledgeDO knowledge,
                                                          List<AiKnowledgeDocumentImageDO> images) {
        List<AiKnowledgeImageChunkRespBO> result = new ArrayList<>();
        if (CollUtil.isEmpty(images)) {
            return result;
        }
        // 1. OCR 模型：开启图片 OCR 才获取；不可用时只用图注
        OcrModel ocrModel = isImageOcrEnabled(knowledge) ? getOcrModelQuietly(knowledge.getOcrModelId()) : null;
        for (AiKnowledgeDocumentImageDO image : images) {
            // 2.1 还没有识别过的图片：识别并回写 OCR 文本
            if (ocrModel != null && image.getOcrText() == null) {
                recognizeQuietly(ocrModel, image);
            }
            // 2.2 拼接分段内容：内容为空的图片不生成分段
            String content = buildChunkContent(image);
            if (StrUtil.isNotBlank(content)) {
                result.add(new AiKnowledgeImageChunkRespBO().setImageId(image.getId()).setContent(content));
            }
        }
        return result;
    }

    /**
     * 是否做图片 OCR：选择了 OCR 模型，且解析配置里开启了图片 OCR
     */
    private static boolean isImageOcrEnabled(AiKnowledgeDO knowledge) {
        return knowledge != null && knowledge.getOcrModelId() != null && knowledge.getParseConfig() != null
                && Boolean.TRUE.equals(knowledge.getParseConfig().getImageOcrEnabled());
    }

    /**
     * 获得 OCR 模型：模型不可用时只记录日志，返回 null
     */
    private OcrModel getOcrModelQuietly(Long modelId) {
        try {
            return modelService.getOcrModel(modelId);
        } catch (Exception ex) {
            log.warn("[buildKnowledgeDocumentImageChunkList][OCR 模型({}) 不可用，仅使用图注，原因({})]", modelId, ex.getMessage());
            return null;
        }
    }

    /**
     * 识别图片文字并回写 OCR 文本：失败只记录日志，下次处理时重试
     */
    private void recognizeQuietly(OcrModel ocrModel, AiKnowledgeDocumentImageDO image) {
        try {
            byte[] bytes = HttpUtil.downloadBytes(image.getUrl());
            String mimeType = FileTypeUtils.getMineType(bytes);
            String text = ocrModel.call(new OcrPrompt(new Media(MimeType.valueOf(mimeType),
                    new ByteArrayResource(bytes)))).getResult().getOutput();
            image.setOcrText(StrUtil.trim(text)); // 无文字时为空串，表示已识别过
            imageMapper.updateById(new AiKnowledgeDocumentImageDO().setId(image.getId()).setOcrText(image.getOcrText()));
        } catch (Exception ex) {
            log.warn("[recognizeQuietly][imageId({}) OCR 失败({})]", image.getId(), ex.getMessage());
        }
    }

    /**
     * 拼接派生分段内容：图注（缺省用图号 + 图题）、章节、OCR 文本；已包含在前面内容中的部分不重复
     */
    static String buildChunkContent(AiKnowledgeDocumentImageDO image) {
        List<String> parts = new ArrayList<>();
        // 1. 图注：缺省用图号 + 图题
        String label = image.getCaption();
        if (StrUtil.isEmpty(label)) {
            label = StrUtil.trim(StrUtil.nullToEmpty(image.getFigureNo()) + " " + StrUtil.nullToEmpty(image.getFigureTitle()));
        }
        if (StrUtil.isNotEmpty(label)) {
            parts.add(label);
        }
        // 2. 章节
        if (StrUtil.isNotEmpty(image.getSectionTitle())) {
            parts.add("章节：" + image.getSectionTitle());
        }
        // 3. OCR 文本：已包含在图注里的不重复
        String ocr = image.getOcrText();
        if (StrUtil.isNotEmpty(ocr) && !StrUtil.contains(label, ocr)) {
            parts.add(ocr);
        }
        // 4. 拼接并限制长度
        String content = String.join("\n", parts);
        return content.length() > IMAGE_CHUNK_MAX_LENGTH ? content.substring(0, IMAGE_CHUNK_MAX_LENGTH) : content;
    }

    @Override
    public void updateKnowledgeDocumentImageChunkId(Long imageId, Long chunkId) {
        imageMapper.updateById(new AiKnowledgeDocumentImageDO().setId(imageId).setChunkId(chunkId));
    }

    @Override
    public void clearKnowledgeDocumentImageChunkIdByChunkIds(Collection<Long> chunkIds) {
        if (CollUtil.isEmpty(chunkIds)) {
            return;
        }
        imageMapper.updateChunkIdToNullByChunkIds(chunkIds);
    }

    // ========== 删除 ==========

    @Override
    public void deleteKnowledgeDocumentImageByDocumentId(Long documentId) {
        imageMapper.deleteByDocumentId(documentId);
    }

    @Override
    public void deleteKnowledgeDocumentImageByKnowledgeId(Long knowledgeId) {
        imageMapper.deleteByKnowledgeId(knowledgeId);
    }

    // ========== 查询 ==========

    @Override
    public AiKnowledgeDocumentImageDO getKnowledgeDocumentImage(Long id) {
        return imageMapper.selectById(id);
    }

    @Override
    public List<AiKnowledgeDocumentImageDO> getKnowledgeDocumentImageListByDocumentId(Long documentId) {
        return imageMapper.selectListByDocumentId(documentId);
    }

    @Override
    public List<AiKnowledgeDocumentImageDO> getKnowledgeDocumentImageListByChunkIds(Collection<Long> chunkIds) {
        if (CollUtil.isEmpty(chunkIds)) {
            return Collections.emptyList();
        }
        return imageMapper.selectListByChunkIds(chunkIds);
    }

    @Override
    public int getKnowledgeDocumentImageCountByDocumentId(Long documentId) {
        return imageMapper.selectCountByDocumentId(documentId).intValue();
    }

}
