package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.HexUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.SHARE_UPLOAD_INVALID;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link SurveyFileUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyFileUtilsTest {

    @Test
    public void testIsAllowedExtension() {
        assertTrue(SurveyFileUtils.isAllowedExtension("png"));
        for (String extension : new String[]{"html", "htm", "svg", "js", "jsp", "", null}) {
            assertFalse(SurveyFileUtils.isAllowedExtension(extension));
        }
    }

    @ParameterizedTest
    @CsvSource({
            // 图片
            "jpg,FFD8FFE000104A464946", "jpeg,FFD8FFE1", "png,89504E470D0A1A0A0000", "gif,474946383761", "gif,474946383961",
            "webp,524946460000000057454250", "bmp,424D3600",
            // 文档
            "pdf,255044462D312E37", "doc,D0CF11E0A1B11AE1", "xls,D0CF11E0A1B11AE1", "ppt,D0CF11E0A1B11AE1",
            "wps,D0CF11E0A1B11AE1", "et,D0CF11E0A1B11AE1", "dps,D0CF11E0A1B11AE1", "wps,504B030414", "doc,504B030414",
            "docx,504B030414", "xlsx,504B030414", "pptx,504B030414", "ofd,504B030414",
            // 压缩包；504B0506 为空压缩包
            "zip,504B030414", "zip,504B0506", "rar,526172211A07", "7z,377ABCAF271C0004",
            // 音视频
            "mp3,49443303", "mp3,FFFB9064", "wav,524946460000000057415645", "avi,524946460000000041564920",
            "mp4,000000186674797069736F6D", "mov,00000014667479707174", "m4a,00000020667479704D344120",
            "heic,000000186674797068656963", "webm,1A45DFA3"})
    public void testValidateFileContent_success(String extension, String hex) {
        assertDoesNotThrow(() -> SurveyFileUtils.validateFileContent(extension, HexUtil.decodeHex(hex)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"姓名,年龄\n张三,18", "\uFEFF姓名,年龄", "<张三> 的备注", "标签用法：<script> 与 <svg>"})
    public void testValidateFileContent_text(String content) {
        // 调用，并断言：普通文本中提到标签时不拦截
        for (String extension : new String[]{"txt", "csv"}) {
            assertDoesNotThrow(() -> SurveyFileUtils.validateFileContent(extension, content.getBytes(StandardCharsets.UTF_8)));
        }
    }

    @ParameterizedTest
    @CsvSource({
            // 其它类型修改后缀，4D5A 为 Windows 可执行文件
            "jpg,89504E470D0A1A0A", "png,FFD8FFE0", "gif,4749463838", "pdf,504B0304", "docx,D0CF11E0", "zip,526172211A07",
            "xlsx,4D5A9000", "doc,4D5A9000", "rar,504B0304", "7z,504B0304", "bmp,4D5A9000", "mp3,FF1F", "webm,4D5A9000",
            // 文件头相同，但格式标记不同
            "webp,524946460000000057415645", "wav,524946460000000041564920", "avi,524946460000000057454250",
            "mp4,66747970000000186674", "heic,FFD8FFE0",
            // 长度不足
            "png,89504E47", "webp,52494646", "mp4,00000018", "mp3,FF",
            // 文本包含空字节
            "txt,4D5A9000", "csv,610062"})
    public void testValidateFileContent_mismatch(String extension, String hex) {
        assertServiceException(() -> SurveyFileUtils.validateFileContent(extension, HexUtil.decodeHex(hex)),
                SHARE_UPLOAD_INVALID, "文件内容与类型不匹配");
    }

    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "<!DOCTYPE html><html></html>", "<HTML><body></body></HTML>",
            "\uFEFF \r\n\t<svg onload=\"alert(1)\"></svg>", "<?xml version=\"1.0\"?><svg></svg>", "<!-- 图片 -->\n<svg></svg>"})
    public void testValidateFileContent_script(String content) {
        // 调用，并断言异常：无论扩展名是什么都拦截
        for (String extension : new String[]{"jpg", "png", "pdf", "docx", "txt", "csv"}) {
            assertServiceException(() -> SurveyFileUtils.validateFileContent(extension, content.getBytes(StandardCharsets.UTF_8)),
                    SHARE_UPLOAD_INVALID, "不允许上传包含脚本的文件");
        }
    }

}
