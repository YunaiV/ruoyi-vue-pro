package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.AJ_PDF_IMPORT_FAILED;

/**
 * 用 PDFBox 把 PDF 文件转成 PDF 套打快照（yudao-univer 的 IPdfUnitData）：原 PDF 作为底图，每页一张，元素为空
 *
 * 结果同 yudao-univer 浏览器导入（pdf-io.service.ts 的 fallbackReadFileAsOverlay + ImportPdfSourceCommand，提交 4b140af）：
 * 1. sourceDocumentRef：id 为 src- 加 6 位随机串，fileName、mimeType（application/pdf）、dataUri（base64 的 data URI）、pageCount
 * 2. 每页：id 为 page- 加 6 位随机串，title 为「Page 序号」，sourcePageNumber 为从 1 开始的页序号，
 *    pageSize 为该页 MediaBox 的宽高（preset 为 CUSTOM），backgroundColor 为白色；document.pageSize 为第一页的尺寸
 * 3. 页面自身的旋转（/Rotate）随底图保留，不写进 rotation（同 yudao-univer）
 *
 * 与 yudao-univer 的差异：
 * 1. 底图是经 {@link AjPdfSanitizer} 去掉活动内容后重新保存的 PDF，不是原文件字节；去掉的内容作为提示返回
 * 2. 有打开密码的 PDF 拒绝（yudao-univer 忽略加密，解析失败时按 A4 一页处理）；不是 PDF、没有页面时拒绝
 *
 * 链路位置：只做转换，不保存。导入接口把结果快照与 warnings 返回给前端；库里保存的是快照 JSON（含底图的 data URI），
 * 没有单独的 PDF 文件。预览响应里的 pdfData 是预览时由 {@link AjPdfWriter} 生成再 Base64 返回的，不在这里生成，也不入库。
 * 与 Word、Excel 导入器的差异：Word、Excel 把文件内容转成文档、单元格，PDF 不解析内容，原页面整体作为底图保留，元素为空，由用户在其上套打
 *
 * @author 芋道源码
 */
public final class AjPdfImporter {

    /**
     * PDF 文件头在文件开头多少字节内：同 PDF 阅读器的宽松做法，允许前面有少量垃圾字节
     */
    private static final int HEADER_SEARCH_BYTES = 1024;

    private AjPdfImporter() {
    }

    /**
     * 转换结果
     */
    @Getter
    @AllArgsConstructor
    public static class Result {

        /**
         * PDF 快照
         */
        private final JSONObject snapshot;
        /**
         * 页数
         */
        private final int pageCount;
        /**
         * 去掉、改动的内容
         */
        private final List<AjPdfSanitizer.Warning> warnings;

    }

    /**
     * 读取 PDF
     *
     * @param content  PDF 文件内容
     * @param fileName 文件名（含扩展名），可为 null
     * @return 快照与提示
     */
    public static Result read(byte[] content, String fileName) throws IOException {
        // 1. 校验是 PDF：文件头 %PDF-
        if (!hasPdfHeader(content)) {
            throw exception(AJ_PDF_IMPORT_FAILED, "不是 PDF 文件");
        }
        // 2. 加载：有打开密码的拒绝；只有权限密码的可以加载，去掉加密
        try (PDDocument document = load(content)) {
            int pageCount = document.getNumberOfPages();
            if (pageCount == 0) {
                throw exception(AJ_PDF_IMPORT_FAILED, "PDF 没有页面");
            }
            // 3. 去掉活动内容，重新保存作为底图
            List<AjPdfSanitizer.Warning> warnings = AjPdfSanitizer.sanitize(document);
            JSONArray pageSizes = new JSONArray();
            for (int i = 0; i < pageCount; i++) {
                PDRectangle mediaBox = document.getPage(i).getMediaBox();
                pageSizes.add(new JSONObject().fluentPut("width", round(mediaBox.getWidth()))
                        .fluentPut("height", round(mediaBox.getHeight())).fluentPut("preset", "CUSTOM"));
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            // 4. 组装快照
            return new Result(buildSnapshot(out.toByteArray(), fileName, pageSizes), pageCount, warnings);
        }
    }

    /**
     * 加载 PDF；有打开密码时抛业务异常
     */
    static PDDocument load(byte[] content) throws IOException {
        try {
            return Loader.loadPDF(content);
        } catch (InvalidPasswordException ex) {
            throw exception(AJ_PDF_IMPORT_FAILED, "PDF 设置了打开密码，请先去掉密码");
        }
    }

    /**
     * 文件开头 {@link #HEADER_SEARCH_BYTES} 字节内是否有 %PDF- 文件头
     */
    static boolean hasPdfHeader(byte[] content) {
        if (content == null) {
            return false;
        }
        String head = new String(content, 0, Math.min(content.length, HEADER_SEARCH_BYTES), StandardCharsets.ISO_8859_1);
        return head.contains("%PDF-");
    }

    /**
     * 组装快照
     *
     * @param pdf       去掉活动内容后重新保存的 PDF，作为底图嵌进 sourceDocumentRef
     * @param fileName  文件名，为空时用 imported.pdf；去掉扩展名作为快照名称
     * @param pageSizes 每页的尺寸
     */
    private static JSONObject buildSnapshot(byte[] pdf, String fileName, JSONArray pageSizes) {
        String name = StrUtil.blankToDefault(fileName, "imported.pdf");
        // 1. 页面：每页对应底图的一页
        JSONObject pages = new JSONObject();
        JSONArray pageOrder = new JSONArray();
        JSONObject elementsByPage = new JSONObject();
        JSONObject elementOrderByPage = new JSONObject();
        for (int i = 0; i < pageSizes.size(); i++) {
            String pageId = "page-" + RandomUtil.randomString(6);
            pages.put(pageId, new JSONObject().fluentPut("id", pageId).fluentPut("title", "Page " + (i + 1))
                    .fluentPut("sourcePageNumber", i + 1).fluentPut("pageSize", pageSizes.getJSONObject(i))
                    .fluentPut("backgroundColor", "#ffffff"));
            pageOrder.add(pageId);
            elementsByPage.put(pageId, new JSONObject());
            elementOrderByPage.put(pageId, new JSONArray());
        }
        // 2. 快照：字段顺序同 yudao-univer 的 createDefaultPdfUnitData
        JSONObject sourceDocumentRef = new JSONObject().fluentPut("id", "src-" + RandomUtil.randomString(6))
                .fluentPut("fileName", name).fluentPut("mimeType", "application/pdf")
                .fluentPut("dataUri", "data:application/pdf;base64," + Base64.encode(pdf))
                .fluentPut("pageCount", pageSizes.size());
        JSONObject document = new JSONObject().fluentPut("pageSize", pageSizes.getJSONObject(0).clone())
                .fluentPut("pages", pages).fluentPut("pageOrder", pageOrder);
        JSONObject editState = new JSONObject().fluentPut("elementsByPage", elementsByPage)
                .fluentPut("elementOrderByPage", elementOrderByPage);
        return new JSONObject().fluentPut("schema", AjPdfWriter.SCHEMA).fluentPut("schemaVersion", AjPdfWriter.SCHEMA_VERSION)
                .fluentPut("id", "pdf-" + RandomUtil.randomString(6)).fluentPut("rev", 1)
                .fluentPut("name", StrUtil.blankToDefault(FileNameUtil.mainName(name), name))
                .fluentPut("sourceDocumentRef", sourceDocumentRef).fluentPut("document", document)
                .fluentPut("editState", editState).fluentPut("resourceBindings", new JSONObject())
                .fluentPut("metadata", new JSONObject());
    }

    /**
     * 保留两位小数，同 yudao-univer 的 mmToPt
     */
    private static double round(float value) {
        return Math.round(value * 100) / 100d;
    }

}
