package cn.iocoder.yudao.framework.common.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 内容类型（Content-Type、MIME）枚举
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum ContentTypeEnum {

    OCTET_STREAM("application/octet-stream", "二进制流"),
    PDF("application/pdf", "PDF 文档"),
    DOCX("application/vnd.openxmlformats-officedocument.wordprocessingml.document", "Word 文档"),
    XLSX("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "Excel 文档"),
    CSV("text/csv;charset=UTF-8", "CSV 文件"),
    ZIP("application/zip", "ZIP 压缩包"),

    PNG("image/png", "PNG 图片"),
    JPEG("image/jpeg", "JPEG 图片"),
    GIF("image/gif", "GIF 图片"),
    BMP("image/bmp", "BMP 图片");

    /**
     * 类型，如 application/pdf
     */
    private final String type;
    /**
     * 类型名
     */
    private final String name;

}
