package cn.iocoder.yudao.module.survey.service.ocr;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyOcrRecognizeRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyOcrStatusRespVO;
import cn.iocoder.yudao.module.survey.dal.redis.ocr.SurveyOcrRateLimitRedisDAO;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.framework.ocr.config.SurveyOcrProperties;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.SurveyOcrClientFactory;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrRequestDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.client.dto.SurveyOcrResultDTO;
import cn.iocoder.yudao.module.survey.framework.ocr.core.enums.SurveyOcrClientEnum;
import cn.iocoder.yudao.module.survey.service.survey.SurveyVersionService;
import cn.iocoder.yudao.module.survey.util.SurveyFileUtils;
import com.google.common.annotations.VisibleForTesting;
import jakarta.annotation.Resource;
import lombok.SneakyThrows;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.multipart.MultipartFile;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.*;

/**
 * 问卷 OCR 识图填表 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class SurveyOcrServiceImpl implements SurveyOcrService {

    /**
     * 允许识别的图片扩展名
     */
    private static final List<String> IMAGE_EXTENSIONS = Arrays.asList("jpg", "jpeg", "png", "webp", "bmp");
    /**
     * 每 MB 对应的字节数
     */
    private static final long BYTES_PER_MB = 1024 * 1024L;

    @Resource
    private SurveyOcrRateLimitRedisDAO ocrRateLimitRedisDAO;

    @Resource
    private SurveyVersionService versionService;

    @Resource
    private SurveyOcrClientFactory ocrClientFactory;
    @Resource
    private SurveyOcrProperties ocrProperties;

    @Override
    public SurveyOcrStatusRespVO getConfigStatus() {
        SurveyOcrClientEnum client = ocrProperties.getClient();
        return new SurveyOcrStatusRespVO().setEnabled(isEnabled()).setClient(client.getCode()).setClientName(client.getName());
    }

    @Override
    public boolean isEnabled() {
        return ocrProperties.getClient() != SurveyOcrClientEnum.NOT_PROVIDE;
    }

    @Override
    public SurveyOcrRecognizeRespVO recognize(SurveyOcrSceneEnum scene, byte[] imageBytes, String extension,
                                              String rateLimitKey) {
        // 1. 校验识别频率，每次请求都计数
        validateRateLimit(rateLimitKey, ocrProperties.getRateLimitPerMinute());

        // 2. 识别
        return recognize(scene, imageBytes, extension);
    }

    private SurveyOcrRecognizeRespVO recognize(SurveyOcrSceneEnum scene, byte[] imageBytes, String extension) {
        // 1.1 校验是否已配置服务商
        if (!isEnabled()) {
            throw exception(OCR_NOT_CONFIGURED);
        }
        // 1.2 校验图片
        String imageExtension = StrUtil.nullToEmpty(extension).toLowerCase();
        validateImage(imageBytes, imageExtension);

        // 2. 识别
        SurveyOcrResultDTO result = ocrClientFactory.getDefaultClient().recognize(new SurveyOcrRequestDTO().setScene(scene)
                .setImageBytes(imageBytes).setImageBase64(Base64.encode(imageBytes)).setMimeType(getMimeType(imageExtension)));
        return new SurveyOcrRecognizeRespVO().setScene(result.getScene().getCode()).setClient(result.getClient().getCode())
                .setRawText(result.getRawText()).setFields(result.getFields());
    }

    @Override
    @SneakyThrows
    public SurveyOcrRecognizeRespVO recognizeQuestion(Long surveyId, Integer version, String questionKey,
                                                      MultipartFile file, String rateLimitKey, Integer surveyMaxCount) {
        // 1.1 校验题目已开启识图填表；只支持顶层题目
        SurveyQuestion question = SurveyValueUtils.findQuestion(
                versionService.getSchema(surveyId, version).getQuestions(), questionKey);
        SurveyOcrSceneEnum scene = question != null && SurveyValueUtils.isOcrEnabled(question)
                ? SurveyValueUtils.getOcrScene(question) : null;
        if (scene == null) {
            throw exception(OCR_QUESTION_INVALID);
        }
        // 1.2 校验识别频率，每次请求都计数；先校验单个 IP 或用户，避免它耗尽整个问卷的次数
        validateRateLimit(rateLimitKey, ocrProperties.getRateLimitPerMinute());
        if (surveyMaxCount != null) {
            validateRateLimit("survey:" + surveyId, surveyMaxCount);
        }
        // 1.3 读取内容之前先校验大小，避免超大图片占用内存
        validateImageSize(file.getSize());

        // 2. 识别，场景以题目配置为准
        return recognize(scene, file.getBytes(), FileUtil.extName(file.getOriginalFilename()));
    }

    @VisibleForTesting
    void validateRateLimit(String rateLimitKey, Integer maxCount) {
        if (!ocrRateLimitRedisDAO.tryAcquire(rateLimitKey, maxCount)) {
            throw exception(OCR_RATE_LIMITED);
        }
    }

    @VisibleForTesting
    void validateImageSize(long size) {
        if (size > ocrProperties.getMaxImageMb() * BYTES_PER_MB) {
            throw exception(OCR_IMAGE_INVALID, "图片不能超过 " + ocrProperties.getMaxImageMb() + " MB");
        }
    }

    @VisibleForTesting
    void validateImage(byte[] imageBytes, String extension) {
        if (ArrayUtil.isEmpty(imageBytes)) {
            throw exception(OCR_IMAGE_INVALID, "图片内容为空");
        }
        validateImageSize(imageBytes.length);
        if (!IMAGE_EXTENSIONS.contains(extension)) {
            throw exception(OCR_IMAGE_INVALID, "仅支持 JPG、PNG、WEBP、BMP 图片");
        }
        SurveyFileUtils.validateFileContent(extension, imageBytes);
    }

    private static String getMimeType(String extension) {
        return "image/" + ("jpg".equals(extension) ? "jpeg" : extension);
    }

}
