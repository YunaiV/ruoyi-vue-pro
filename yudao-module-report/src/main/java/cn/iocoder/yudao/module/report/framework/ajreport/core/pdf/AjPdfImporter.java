package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import cn.hutool.core.codec.Base64;
import cn.hutool.core.io.file.FileNameUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.cos.COSArray;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageTree;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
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
 * 3. 页面自身的旋转（/Rotate）随底图保留，不写进 rotation（同 yudao-univer）；带旋转、页面框（MediaBox）原点不是 (0, 0)、
 *    或裁剪框（CropBox）与页面框不一致的页面拒绝，同前端浏览器导入（AJ_PDF_DECODE_OPTIONS 的 rejectRotatedOrCroppedPages）
 *
 * 与 yudao-univer 的差异：
 * 1. 底图是经 {@link AjPdfSanitizer} 去掉活动内容后重新保存的 PDF，不是原文件字节；去掉的内容作为提示返回
 * 2. 有打开密码的 PDF 拒绝（yudao-univer 忽略加密，解析失败时按 A4 一页处理）；不是 PDF、没有页面时拒绝
 * 3. 带旋转、或裁剪框与页面框不一致的页面拒绝（yudao-univer 默认接受）：后台导出可以原样保留这类底图，
 *    但匿名分享把底图渲染成图片时方向、显示范围与叠加坐标对不上（见 AjPdfWriter#rasterBasePage），
 *    在入口拒绝，同一份模板不会出现后台可用、分享不可用。已保存的模板不受影响：后台照常导出，匿名分享仍按页报错。
 *    页面框原点不是 (0, 0) 的页面只为与浏览器导入一致而拒绝：输出按页面框定位，已保存的这类模板后台、匿名分享都照常导出
 *
 * 链路位置：只做转换，不保存。导入接口把结果快照与 warnings 返回给前端；库里保存的是快照 JSON（含底图的 data URI），
 * 没有单独的 PDF 文件。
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
            validatePages(document);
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
     * 校验每页不带旋转、页面框原点为 (0, 0)、裁剪框与页面框一致，规则同前端浏览器导入（yudao-univer 1.6.207 pdf-strict-viewer 的 rejectRotatedOrCroppedPages，pdf-lib）：
     * 1. 读页面及其上级页面树继承的原始 /Rotate、/CropBox、/MediaBox。不用 PDPage#getRotation、#getCropBox：
     *    前者把不是 90 倍数的角度当 0，后者先裁到 MediaBox，比页面大的裁剪框会被放过
     * 2. 旋转缺省为 0，按 360 取余后不为 0 的拒绝（360°、-360° 有效）
     * 3. 页面框按 [x1 y1 x2 y2] 原样取 x1、y1，任一绝对值大于 0.01pt 的拒绝（同 pdf-lib 的 getMediaBox）；
     *    页面框缺失或格式不对时按 PDFBox 的缺省页面框，原点为 (0, 0)
     * 4. 裁剪框缺省为页面框；两者都按 [x1 y1 x2 y2] 原样取 x、y、宽（x2 - x1）、高（y2 - y1）逐项比较，误差 0.01pt。
     *    页面框缺失或格式不对时，按 PDFBox 的缺省页面框（同页面尺寸的取法）比较
     * 5. 旋转不是数字、裁剪框不是 4 个数字的，按格式不正确拒绝（浏览器同样解析失败）
     * 6. 数字按文件里的原始文本取双精度值（同 pdf-lib），见 {@link #numberValue(COSNumber)}
     *
     * 不支持的页一次列出
     */
    private static void validatePages(PDDocument document) {
        List<String> problems = new ArrayList<>();
        int pageNumber = 0;
        for (PDPage page : document.getPages()) {
            pageNumber++;
            // 1. 旋转
            Double rotation = pageRotation(page);
            if (rotation == null) {
                problems.add("第 " + pageNumber + " 页的旋转（/Rotate）格式不正确");
            } else if (rotation != 0) {
                problems.add("第 " + pageNumber + " 页带旋转（" + NumberUtil.toStr(rotation) + "°）");
            }
            // 2. 页面框原点
            double[] mediaBox = readBox(PDPageTree.getInheritableAttribute(page.getCOSObject(), COSName.MEDIA_BOX));
            if (mediaBox != null && (Math.abs(mediaBox[0]) > 0.01 || Math.abs(mediaBox[1]) > 0.01)) {
                problems.add("第 " + pageNumber + " 页的页面框（MediaBox）原点不是 (0, 0)");
            }
            // 3. 裁剪框
            Boolean cropMatches = pageCropMatches(page);
            if (cropMatches == null) {
                problems.add("第 " + pageNumber + " 页的裁剪框（CropBox）格式不正确");
            } else if (!cropMatches) {
                problems.add("第 " + pageNumber + " 页的裁剪框（CropBox）与页面框不一致");
            }
        }
        if (!problems.isEmpty()) {
            throw exception(AJ_PDF_IMPORT_FAILED, String.join("、", problems)
                    + "，暂不支持这类底图，请先把 PDF 转正、去掉裁剪（或重新打印为 PDF）后再导入");
        }
    }

    /**
     * 页面的原始旋转角度（含继承），按 360 取余到 [0, 360)，缺省为 0；不是数字时为 null。
     * 导入与匿名分享输出（{@link AjPdfWriter} 的 rasterBasePage）共用，规则见 {@link #validatePages(PDDocument)}
     */
    static Double pageRotation(PDPage page) {
        COSBase rotate = PDPageTree.getInheritableAttribute(page.getCOSObject(), COSName.ROTATE);
        if (rotate == null) {
            return 0d;
        }
        if (!(rotate instanceof COSNumber)) {
            return null;
        }
        COSNumber number = (COSNumber) rotate;
        return (numberValue(number) % 360 + 360) % 360;
    }

    /**
     * 页面的原始裁剪框（含继承）是否与页面框一致（x、y、宽、高逐项误差小于 0.01pt），没有裁剪框时一致；裁剪框不是 4 个数字时为 null。
     * 页面框缺失或格式不对时，按 PDFBox 的缺省页面框（同页面尺寸的取法）比较。
     * 导入与匿名分享输出（{@link AjPdfWriter} 的 rasterBasePage）共用，规则见 {@link #validatePages(PDDocument)}
     */
    static Boolean pageCropMatches(PDPage page) {
        COSDictionary node = page.getCOSObject();
        COSBase crop = PDPageTree.getInheritableAttribute(node, COSName.CROP_BOX);
        if (crop == null) {
            return true;
        }
        double[] cropBox = readBox(crop);
        if (cropBox == null) {
            return null;
        }
        double[] mediaBox = readBox(PDPageTree.getInheritableAttribute(node, COSName.MEDIA_BOX));
        if (mediaBox == null) {
            PDRectangle box = page.getMediaBox();
            mediaBox = new double[]{box.getLowerLeftX(), box.getLowerLeftY(), box.getWidth(), box.getHeight()};
        }
        for (int i = 0; i < 4; i++) {
            if (Math.abs(mediaBox[i] - cropBox[i]) >= 0.01) {
                return false;
            }
        }
        return true;
    }

    /**
     * 按 pdf-lib 的 asRectangle 读取页面框、裁剪框：[x1 y1 x2 y2] 原样取 x1、y1、x2 - x1、y2 - y1，不调整顺序
     *
     * @return x、y、宽、高；不是 4 个数字的数组时为 null
     */
    private static double[] readBox(COSBase base) {
        if (!(base instanceof COSArray) || ((COSArray) base).size() != 4) {
            return null;
        }
        COSArray array = (COSArray) base;
        double[] values = new double[4];
        for (int i = 0; i < 4; i++) {
            COSBase value = array.getObject(i);
            if (!(value instanceof COSNumber)) {
                return null;
            }
            values[i] = numberValue((COSNumber) value);
        }
        return new double[]{values[0], values[1], values[2] - values[0], values[3] - values[1]};
    }

    /**
     * 数字的双精度值，同 pdf-lib：整数（COSInteger）取原值；小数（COSFloat）只存单精度（floatValue 会把 599.99001 读成 599.98999…，
     * 与 600 的差超过 0.01），但会保留解析时的原始文本，writePDF 原样写出，按它解析为双精度，解析不了时退回单精度值
     */
    private static double numberValue(COSNumber number) {
        if (!(number instanceof COSFloat)) {
            return number.longValue();
        }
        COSFloat decimal = (COSFloat) number;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            decimal.writePDF(out);
            return Double.parseDouble(out.toString(StandardCharsets.ISO_8859_1));
        } catch (IOException | NumberFormatException ex) {
            return decimal.floatValue();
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
