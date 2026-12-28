package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.PUBLIC_UPLOAD_INVALID;

/**
 * 问卷附件工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyFileUtils {

    /**
     * 允许上传的扩展名，小写且不带点；html、svg、js 等可在浏览器中执行脚本的文件不在其中
     */
    private static final Set<String> ALLOWED_EXTENSIONS = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic",
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "csv", "wps", "et", "dps", "ofd",
            "zip", "rar", "7z", "mp3", "wav", "m4a", "mp4", "mov", "avi", "webm"));

    /**
     * 手写签名允许的扩展名
     */
    private static final List<String> SIGNATURE_EXTENSIONS = Arrays.asList("png", "jpg", "jpeg");
    /**
     * 每 MB 对应的字节数
     */
    private static final long BYTES_PER_MB = 1024 * 1024L;

    /**
     * 是否为允许上传的扩展名
     *
     * @param extension 小写扩展名，不带点
     * @return 是否允许
     */
    public static boolean isAllowedExtension(String extension) {
        return ALLOWED_EXTENSIONS.contains(extension);
    }

    /**
     * 查找题目，包含子表单中的子题
     *
     * @param questions 题目列表
     * @param questionKey 题目 Key
     * @return 题目，不存在时返回空
     */
    public static SurveyQuestion findQuestion(List<SurveyQuestion> questions, String questionKey) {
        for (SurveyQuestion question : CollUtil.emptyIfNull(questions)) {
            SurveyQuestion found = questionKey.equals(question.getKey()) ? question
                    : findQuestion(question.getChildren(), questionKey);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * 校验文件的类型与大小
     *
     * @param question 题目，可为空
     * @param extension 小写扩展名，不带点
     * @param size 文件大小，单位：字节
     * @param maxUploadMb 单文件上传上限，单位：MB
     */
    public static void validateFile(SurveyQuestion question, String extension, long size, Integer maxUploadMb) {
        SurveyQuestionTypeEnum type = question != null ? SurveyQuestionTypeEnum.of(question.getType()) : null;
        if (type != SurveyQuestionTypeEnum.UPLOAD && type != SurveyQuestionTypeEnum.SIGNATURE) {
            throw exception(PUBLIC_UPLOAD_INVALID, "题目不支持上传");
        }
        // 1. 类型
        List<String> accept = type == SurveyQuestionTypeEnum.SIGNATURE ? SIGNATURE_EXTENSIONS
                : ObjUtil.defaultIfNull(SurveyValueUtils.asKeys(SurveyValueUtils.getProp(question, "accept")),
                Collections.<String>emptyList());
        boolean image = "image".equals(SurveyValueUtils.getProp(question, "uploadKind"));
        if (!isAllowedExtension(extension)
                || !SurveyFormatUtils.isAcceptedFile("file." + extension, image, accept)) {
            throw exception(PUBLIC_UPLOAD_INVALID, "不支持该文件类型");
        }
        // 2. 大小
        if (size <= 0) {
            throw exception(PUBLIC_UPLOAD_INVALID, "文件内容为空");
        }
        BigDecimal maxMb = BigDecimal.valueOf(maxUploadMb);
        BigDecimal questionMaxMb = SurveyValueUtils.getDecimalProp(question, "maxSizeMb");
        if (questionMaxMb != null && questionMaxMb.signum() > 0) {
            maxMb = maxMb.min(questionMaxMb);
        }
        if (BigDecimal.valueOf(size).compareTo(maxMb.multiply(BigDecimal.valueOf(BYTES_PER_MB))) > 0) {
            throw exception(PUBLIC_UPLOAD_INVALID, "单个文件不能超过 " + maxMb.stripTrailingZeros().toPlainString() + " MB");
        }
    }

}
