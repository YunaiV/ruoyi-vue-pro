package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.exceptions.ExceptionUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpUtil;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.image.vo.midjourney.AiMidjourneyImagineReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AbstractAiImageModel;
import cn.iocoder.yudao.module.ai1.framework.ai.core.image.AiImageOptions;
import com.volcengine.ark.runtime.model.images.generation.GenerateImagesRequest;
import com.volcengine.ark.runtime.model.images.generation.ResponseFormat;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.exception.HttpException;
import dev.langchain4j.exception.LangChain4jException;
import dev.langchain4j.model.image.ImageModel;
import dev.langchain4j.model.output.Response;

import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * AI 绘图的工具类
 *
 * @author 芋道源码
 */
public class AiImageUtils {

    /**
     * Seedream 是否添加水印
     */
    public static final Boolean SEEDREAM_WATERMARK = false;
    /**
     * Seedream 的提示词优化模式
     */
    public static final String SEEDREAM_OPTIMIZE_PROMPT_MODE = "standard";

    /**
     * 构建 AI 绘图的参数（提示词在调用时传入）：从绘图记录与 {@link AiImageDO.Options} 显式映射，各平台只使用其中自己支持的参数
     *
     * 1. OpenAI：模型、宽高、质量
     * 2. 硅基流动：模型、宽高、反向提示词、随机种子、步数、引导系数；参考图取第 1 张
     * 3. Stability AI：模型、宽高、随机种子、步数、引导系数、采样方法、风格预设、CLIP 引导预设；为空时由 StabilityAiImageModel 补齐与 Spring AI 一致的默认值
     * 4. 通义万相：模型、宽高
     *
     * @param image 绘图记录
     * @return 绘图参数
     */
    public static AiImageOptions buildImageOptions(AiImageDO image) {
        AiImageDO.Options options = ObjUtil.defaultIfNull(image.getOptions(), new AiImageDO.Options());
        AiImageDO.InputImage reference = CollUtil.getFirst(image.getInputImages());
        return AiImageOptions.builder().model(image.getModel())
                .negativePrompt(image.getNegativePrompt())
                .width(image.getWidth()).height(image.getHeight())
                .quality(options.getQuality())
                .seed(options.getSeed()).steps(options.getSteps())
                .cfgScale(options.getCfgScale() != null ? options.getCfgScale().floatValue() : null)
                .sampler(options.getSampler()).stylePreset(options.getStylePreset())
                .clipGuidancePreset(options.getClipGuidancePreset())
                .image(reference != null ? reference.getUrl() : null)
                .build();
    }

    /**
     * 调用绘图模型生成图片，返回图片内容
     *
     * 原生客户端（如 OpenAiImageModel）抛出的 {@link LangChain4jException} 消息是平台的响应原文，会被落库展示、写入日志：
     * 转成只含 HTTP 状态码与限长错误说明的 {@link IllegalStateException}，不带原异常，避免日志链输出完整响应；
     * 自有协议模型的异常已是可展示的说明，原样抛出
     *
     * @param imageModel 绘图模型，已绑定本次绘图参数
     * @param prompt     提示词
     * @return 图片内容
     */
    public static byte[] generateImage(ImageModel imageModel, String prompt) {
        Response<Image> response;
        try {
            response = imageModel.generate(prompt);
        } catch (LangChain4jException ex) {
            HttpException httpException = (HttpException) ExceptionUtil.getCausedBy(ex, HttpException.class);
            if (httpException == null) {
                throw new IllegalStateException("绘图服务不可达或超时");
            }
            String errorMessage = AbstractAiImageModel.parseErrorMessage(httpException.getMessage());
            throw new IllegalStateException("绘图服务返回 HTTP " + httpException.statusCode()
                    + (StrUtil.isNotBlank(errorMessage) ? "：" + errorMessage : ""));
        }
        return getImageContent(response);
    }

    /**
     * 读取绘图结果的图片内容：优先 Base64，其次下载图片地址
     *
     * @param response 绘图结果
     * @return 图片内容
     */
    private static byte[] getImageContent(Response<Image> response) {
        Image image = response != null ? response.content() : null;
        if (image == null || (StrUtil.isBlank(image.base64Data()) && image.url() == null)) {
            throw new IllegalStateException("生成结果为空");
        }
        return StrUtil.isNotBlank(image.base64Data()) ? Base64.decode(image.base64Data())
                : HttpUtil.downloadBytes(image.url().toString());
    }

    /**
     * 下载图片，转换为 Base64 的 Data URL（Midjourney Proxy 提交图片使用）
     *
     * @param url 图片地址
     * @return Data URL
     */
    public static String toBase64DataUrl(String url) {
        return "data:image/png;base64," + Base64.encode(HttpUtil.downloadBytes(url));
    }

    // ========== Seedream ==========

    /**
     * 构建 Seedream 请求：单图输出、返回 URL；参考图按顺序提交
     *
     * 注意：不传 sequential_image_generation（组图），官方默认 disabled 即单图；Seedream 5.0 pro / flash 不支持该参数，传了会报错
     */
    public static GenerateImagesRequest buildSeedreamRequest(AiImageDO image) {
        AiImageDO.SeedreamOptions options = ObjUtil.defaultIfNull(image.getSeedreamOptions(), new AiImageDO.SeedreamOptions());
        GenerateImagesRequest.OptimizePromptOptions optimizePromptOptions = new GenerateImagesRequest.OptimizePromptOptions();
        optimizePromptOptions.setMode(SEEDREAM_OPTIMIZE_PROMPT_MODE);
        GenerateImagesRequest.Builder builder = GenerateImagesRequest.builder()
                .model(image.getModel()).prompt(image.getPrompt())
                .size(options.getSize())
                .responseFormat(ResponseFormat.Url)
                .watermark(ObjUtil.defaultIfNull(options.getWatermark(), SEEDREAM_WATERMARK))
                .optimizePromptOptions(optimizePromptOptions);
        List<String> imageUrls = convertList(image.getInputImages(), AiImageDO.InputImage::getUrl);
        if (CollUtil.isNotEmpty(imageUrls)) {
            builder.image(imageUrls);
        }
        return builder.build();
    }

    // ========== Midjourney ==========

    /**
     * 拼接实际提交的提示词：各版本可用的参数，由前端控制
     *
     * 顺序：提示词 --ar 版本 --q --tile --raw --hd --c --s --seed --iw --cref --cw --sref --sw --sv --no
     */
    public static String buildMidjourneyPrompt(AiMidjourneyImagineReqVO reqVO) {
        StringBuilder prompt = new StringBuilder(StrUtil.trim(reqVO.getPrompt()));
        if (!StrUtil.containsIgnoreCase(reqVO.getPrompt(), "--ar ")) {
            prompt.append(" --ar ").append(reqVO.getAspectRatio());
        }
        prompt.append(' ').append(reqVO.getVersion());
        appendMidjourneyParam(prompt, "--q", reqVO.getQuality());
        if (Boolean.TRUE.equals(reqVO.getTile())) {
            prompt.append(" --tile");
        }
        if (Boolean.TRUE.equals(reqVO.getRaw())) {
            prompt.append(" --raw");
        }
        if (Boolean.TRUE.equals(reqVO.getHd())) {
            prompt.append(" --hd");
        }
        appendMidjourneyParam(prompt, "--c", reqVO.getChaos());
        appendMidjourneyParam(prompt, "--s", reqVO.getStylize());
        appendMidjourneyParam(prompt, "--seed", reqVO.getSeed() != null && reqVO.getSeed() >= 0 ? reqVO.getSeed() : null);
        if (CollUtil.isNotEmpty(reqVO.getReferenceImageUrls())) {
            appendMidjourneyParam(prompt, "--iw", reqVO.getImageWeight());
        }
        if (StrUtil.isNotEmpty(reqVO.getCrefUrl())) {
            prompt.append(" --cref ").append(reqVO.getCrefUrl());
            appendMidjourneyParam(prompt, "--cw", reqVO.getCharacterWeight());
        }
        if (StrUtil.isNotEmpty(reqVO.getSrefUrl())) {
            prompt.append(" --sref ").append(reqVO.getSrefUrl());
            appendMidjourneyParam(prompt, "--sw", reqVO.getStyleWeight());
            appendMidjourneyParam(prompt, "--sv", reqVO.getStyleVersion());
        }
        if (StrUtil.isNotBlank(reqVO.getNegativePrompt())) {
            prompt.append(" --no ").append(StrUtil.trim(reqVO.getNegativePrompt()));
        }
        return prompt.toString();
    }

    /**
     * 值不为空时，在提示词末尾追加 Midjourney 参数
     */
    private static void appendMidjourneyParam(StringBuilder prompt, String name, Number value) {
        if (value != null) {
            prompt.append(' ').append(name).append(' ').append(NumberUtil.toStr(value));
        }
    }

    /**
     * 融图尺寸转换为比例：PORTRAIT → 2:3，LANDSCAPE → 3:2，其它 → 1:1
     */
    public static String getDimensionsRatio(String dimensions) {
        if (StrUtil.equals(dimensions, "PORTRAIT")) {
            return "2:3";
        }
        if (StrUtil.equals(dimensions, "LANDSCAPE")) {
            return "3:2";
        }
        return "1:1";
    }

    /**
     * 解析 Midjourney Proxy 的进度，例如说：45% → 45；无法解析时返回 null
     */
    public static Integer parseProgress(String progress) {
        String value = StrUtil.removeSuffix(StrUtil.trim(progress), "%");
        return NumberUtil.isInteger(value) ? Integer.valueOf(value) : null;
    }

}
