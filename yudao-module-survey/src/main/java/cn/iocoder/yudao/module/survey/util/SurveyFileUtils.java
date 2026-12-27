package cn.iocoder.yudao.module.survey.util;

import lombok.experimental.UtilityClass;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * 问卷附件工具类：上传扩展名白名单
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
     * 是否为允许上传的扩展名
     *
     * @param extension 小写扩展名，不带点
     * @return 是否允许
     */
    public static boolean isAllowedExtension(String extension) {
        return ALLOWED_EXTENSIONS.contains(extension);
    }

}
