package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.HexUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyFormatUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SHARE_UPLOAD_INVALID;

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
     * 网页与脚本文件的标记，不区分大小写
     */
    private static final String[] SCRIPT_MARKS = {"<script", "<svg", "<!doctype html", "<html"};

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
            throw exception(SHARE_UPLOAD_INVALID, "题目不支持上传");
        }
        // 1. 类型
        List<String> accept = type == SurveyQuestionTypeEnum.SIGNATURE ? SIGNATURE_EXTENSIONS
                : ObjUtil.defaultIfNull(SurveyValueUtils.asKeys(SurveyValueUtils.getProp(question, "accept")),
                Collections.<String>emptyList());
        boolean image = "image".equals(SurveyValueUtils.getProp(question, "uploadKind"));
        if (!isAllowedExtension(extension)
                || !SurveyFormatUtils.isAcceptedFile("file." + extension, image, accept)) {
            throw exception(SHARE_UPLOAD_INVALID, "不支持该文件类型");
        }
        // 2. 大小
        if (size <= 0) {
            throw exception(SHARE_UPLOAD_INVALID, "文件内容为空");
        }
        BigDecimal maxMb = BigDecimal.valueOf(maxUploadMb);
        BigDecimal questionMaxMb = SurveyValueUtils.getDecimalProp(question, "maxSizeMb");
        if (questionMaxMb != null && questionMaxMb.signum() > 0) {
            maxMb = maxMb.min(questionMaxMb);
        }
        if (BigDecimal.valueOf(size).compareTo(maxMb.multiply(BigDecimal.valueOf(BYTES_PER_MB))) > 0) {
            throw exception(SHARE_UPLOAD_INVALID, "单个文件不能超过 " + maxMb.stripTrailingZeros().toPlainString() + " MB");
        }
    }

    /**
     * 校验文件的内容与扩展名一致，避免修改后缀绕过类型限制
     *
     * @param extension 小写扩展名，不带点
     * @param content 文件内容
     */
    public static void validateFileContent(String extension, byte[] content) {
        // 1. 不能是网页或脚本，否则在浏览器中打开时可能被执行
        if (isScriptContent(content)) {
            throw exception(SHARE_UPLOAD_INVALID, "不允许上传包含脚本的文件");
        }
        // 2. 文件头与扩展名一致
        if (!isContentMatched(extension, content)) {
            throw exception(SHARE_UPLOAD_INVALID, "文件内容与类型不匹配");
        }
    }

    /**
     * 判断内容是否为网页或脚本
     *
     * 忽略 UTF-8 BOM 与开头空白后，以标签开头才需要判断；标签前允许有 XML 声明或注释，因此不要求标记出现在最前面
     */
    private static boolean isScriptContent(byte[] content) {
        int index = hasHex(content, 0, "EFBBBF") ? 3 : 0;
        while (index < content.length && Character.isWhitespace(content[index])) {
            index++;
        }
        if (index >= content.length || content[index] != '<') {
            return false;
        }
        String text = new String(content, index, content.length - index, StandardCharsets.ISO_8859_1);
        return StrUtil.containsAnyIgnoreCase(text, SCRIPT_MARKS);
    }

    /**
     * 判断内容的文件头是否与扩展名一致
     */
    private static boolean isContentMatched(String extension, byte[] content) {
        switch (extension) {
            // 图片
            case "jpg":
            case "jpeg":
                return hasHex(content, 0, "FFD8FF");
            case "png":
                return hasHex(content, 0, "89504E470D0A1A0A");
            case "gif":
                return hasText(content, 0, "GIF87a") || hasText(content, 0, "GIF89a");
            case "webp":
                return hasText(content, 0, "RIFF") && hasText(content, 8, "WEBP");
            case "bmp":
                return hasText(content, 0, "BM");
            // 文档
            case "pdf":
                return hasText(content, 0, "%PDF-");
            case "doc":
            case "xls":
            case "ppt":
            case "wps":
            case "et":
            case "dps":
                // 旧版 Office 为 OLE2 格式；部分软件会以旧后缀保存新版的压缩格式
                return hasHex(content, 0, "D0CF11E0") || hasHex(content, 0, "504B0304");
            case "txt":
            case "csv":
                // 文本没有固定的文件头，含有空字节时为二进制文件
                return !ArrayUtil.contains(content, (byte) 0);
            // 压缩包；新版 Office 与 OFD 也是压缩格式
            case "zip":
            case "docx":
            case "xlsx":
            case "pptx":
            case "ofd":
                return hasHex(content, 0, "504B0304") || hasHex(content, 0, "504B0506");
            case "rar":
                return hasText(content, 0, "Rar!");
            case "7z":
                return hasHex(content, 0, "377ABCAF271C");
            // 音视频
            case "mp3":
                // 没有 ID3 标签时，以 11 位全为 1 的帧同步开头
                return hasText(content, 0, "ID3")
                        || (content.length > 1 && content[0] == (byte) 0xFF && (content[1] & 0xE0) == 0xE0);
            case "wav":
                return hasText(content, 0, "RIFF") && hasText(content, 8, "WAVE");
            case "avi":
                return hasText(content, 0, "RIFF") && hasText(content, 8, "AVI ");
            case "mp4":
            case "mov":
            case "m4a":
            case "heic":
                return hasText(content, 4, "ftyp");
            case "webm":
                return hasHex(content, 0, "1A45DFA3");
            default:
                // 新增允许的扩展名时，需要同时补充文件头
                return false;
        }
    }

    /**
     * 判断内容在指定位置是否为给定的十六进制字节
     */
    private static boolean hasHex(byte[] content, int offset, String hex) {
        return hasBytes(content, offset, HexUtil.decodeHex(hex));
    }

    /**
     * 判断内容在指定位置是否为给定的 ASCII 文本
     */
    private static boolean hasText(byte[] content, int offset, String text) {
        return hasBytes(content, offset, text.getBytes(StandardCharsets.US_ASCII));
    }

    private static boolean hasBytes(byte[] content, int offset, byte[] expected) {
        return content.length >= offset + expected.length
                && Arrays.equals(Arrays.copyOfRange(content, offset, offset + expected.length), expected);
    }

}
