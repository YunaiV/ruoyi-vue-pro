package cn.iocoder.yudao.module.report.framework.ajreport.core.pdf;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.cos.COSBase;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentCatalog;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 去掉 PDF 里的活动内容，只留下打印用的静态页面：导入的底图、导出时叠加前的底图都先经过这里
 *
 * 去掉：
 * 1. 文档的打开动作（OpenAction 为动作时；为目标页时保留）、文档与页面的附加动作（AA）
 * 2. 名称树里的 JavaScript、嵌入附件（EmbeddedFiles）、多媒体（Renditions、AlternatePresentations）；
 *    文档、页面、页面资源里图形对象的关联文件（AF），PDF 包（Collection）
 * 3. 书签（Outlines）：跳转本文档的 GoTo 动作改为目标（Dest），其余动作去掉；书签本身保留
 * 4. 表单：XFA 去掉；表单域先拍平成静态内容（保留外观），拍平失败时连同控件注释一起去掉（提示填写的内容不再显示）
 * 5. 注释：链接、表单控件、多媒体、附件、3D 注释去掉；其余注释（批注、图章等）保留外观，去掉其上的动作；
 *    其中没有外观的（如部分便笺）提示导出时不显示，见 {@link AjPdfWriter}
 * 6. 加密：只有权限密码时去掉加密（调用方负责加载，有打开密码的加载不了）
 *
 * @author 芋道源码
 */
@Slf4j
public final class AjPdfSanitizer {

    /**
     * 整个去掉的注释类型：会触发跳转、脚本、播放、打开附件，或是表单控件
     */
    private static final Set<String> REMOVED_ANNOTATION_SUBTYPES = new HashSet<>(Arrays.asList(
            "Link", "Widget", "Screen", "Movie", "Sound", "RichMedia", "FileAttachment", "3D"));
    /**
     * 名称树里的多媒体：Renditions（媒体播放）、AlternatePresentations（幻灯片，可带脚本）
     */
    private static final List<COSName> MULTIMEDIA_NAME_TREES = Arrays.asList(
            COSName.getPDFName("Renditions"), COSName.getPDFName("AlternatePresentations"));
    /**
     * 关联文件（PDF 2.0）、PDF 包
     */
    private static final COSName AF = COSName.getPDFName("AF");
    /**
     * PDF 文档目录中的附件集合键
     */
    private static final COSName COLLECTION = COSName.getPDFName("Collection");
    /**
     * 文档内跳转动作
     */
    private static final COSName GO_TO = COSName.getPDFName("GoTo");

    private AjPdfSanitizer() {
    }

    /**
     * 去掉或改动的一类内容
     */
    @Data
    @AllArgsConstructor
    public static class Warning {

        /**
         * 类型，见 contract：DECRYPTED、REMOVED_JAVASCRIPT 等
         */
        private String code;
        /**
         * 说明
         */
        private String message;
        /**
         * 个数
         */
        private Integer count;

    }

    /**
     * 原地去掉活动内容
     *
     * @param document 已加载的 PDF
     * @return 去掉、改动的内容，按类型合并；没有时为空列表
     */
    public static List<Warning> sanitize(PDDocument document) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        // 1. 加密：只有权限密码时能加载，保存时去掉加密
        if (document.isEncrypted()) {
            document.setAllSecurityToBeRemoved(true);
            increment(counts, "DECRYPTED", 1);
        }
        // 2. 文档级：打开动作、附加动作、名称树里的脚本与附件
        PDDocumentCatalog catalog = document.getDocumentCatalog();
        COSDictionary catalogDict = catalog.getCOSObject();
        if (catalogDict.getDictionaryObject(COSName.OPEN_ACTION) instanceof COSDictionary) {
            catalogDict.removeItem(COSName.OPEN_ACTION);
            increment(counts, "REMOVED_OPEN_ACTION", 1);
        }
        if (catalogDict.containsKey(COSName.AA)) {
            catalogDict.removeItem(COSName.AA);
            increment(counts, "REMOVED_ADDITIONAL_ACTIONS", 1);
        }
        COSBase names = catalogDict.getDictionaryObject(COSName.NAMES);
        if (names instanceof COSDictionary) {
            if (((COSDictionary) names).containsKey(COSName.JAVA_SCRIPT)) {
                ((COSDictionary) names).removeItem(COSName.JAVA_SCRIPT);
                increment(counts, "REMOVED_JAVASCRIPT", 1);
            }
            if (((COSDictionary) names).containsKey(COSName.EMBEDDED_FILES)) {
                ((COSDictionary) names).removeItem(COSName.EMBEDDED_FILES);
                increment(counts, "REMOVED_EMBEDDED_FILES", 1);
            }
            for (COSName key : MULTIMEDIA_NAME_TREES) {
                if (((COSDictionary) names).containsKey(key)) {
                    ((COSDictionary) names).removeItem(key);
                    increment(counts, "REMOVED_MULTIMEDIA", 1);
                }
            }
        }
        removeAssociatedFiles(catalogDict, counts);
        if (catalogDict.containsKey(COLLECTION)) {
            catalogDict.removeItem(COLLECTION);
            increment(counts, "REMOVED_EMBEDDED_FILES", 1);
        }
        // 3. 书签：只留跳转本文档的目标
        sanitizeOutlines(catalogDict, counts);
        // 4. 表单：去掉 XFA，表单域拍平成静态内容
        sanitizeForm(catalog, counts);
        // 5. 页面：附加动作、关联文件、注释
        for (PDPage page : document.getPages()) {
            if (page.getCOSObject().containsKey(COSName.AA)) {
                page.getCOSObject().removeItem(COSName.AA);
                increment(counts, "REMOVED_ADDITIONAL_ACTIONS", 1);
            }
            removeAssociatedFiles(page.getCOSObject(), counts);
            removeXObjectAssociatedFiles(page, counts);
            sanitizeAnnotations(page, counts);
        }
        // 6. 转成提示
        List<Warning> warnings = new ArrayList<>();
        counts.forEach((code, count) -> warnings.add(new Warning(code, message(code, count), count)));
        return warnings;
    }

    private static void sanitizeForm(PDDocumentCatalog catalog, Map<String, Integer> counts) {
        if (!(catalog.getCOSObject().getDictionaryObject(COSName.ACRO_FORM) instanceof COSDictionary)) {
            return;
        }
        // 用默认修复读取：需要外观（NeedAppearances）的域先生成外观，拍平后才看得见
        PDAcroForm acroForm;
        try {
            acroForm = catalog.getAcroForm();
        } catch (RuntimeException ex) {
            log.warn("[sanitizeForm][表单读取失败，去掉表单]", ex);
            acroForm = null;
        }
        if (acroForm == null) {
            // 读不了表单：控件注释在注释环节整个去掉，填写的内容不再显示
            catalog.getCOSObject().removeItem(COSName.ACRO_FORM);
            increment(counts, "REMOVED_FORM", 1);
            return;
        }
        if (acroForm.hasXFA()) {
            acroForm.setXFA(null);
            increment(counts, "REMOVED_XFA", 1);
        }
        int fieldCount = acroForm.getFields().size();
        if (fieldCount > 0) {
            try {
                acroForm.flatten();
                increment(counts, "FLATTENED_FORM", fieldCount);
            } catch (IOException | RuntimeException ex) {
                // 拍平失败：没拍平的控件注释在注释环节整个去掉，填写的内容不再显示
                log.warn("[sanitizeForm][表单域拍平失败，去掉表单控件]", ex);
                increment(counts, "REMOVED_FORM", fieldCount);
            }
        }
        catalog.getCOSObject().removeItem(COSName.ACRO_FORM);
    }

    /**
     * 去掉关联文件（AF）：值为文件规格的数组，文件内容随 PDF 保存
     */
    private static void removeAssociatedFiles(COSDictionary dict, Map<String, Integer> counts) {
        if (dict != null && dict.containsKey(AF)) {
            dict.removeItem(AF);
            increment(counts, "REMOVED_EMBEDDED_FILES", 1);
        }
    }

    /**
     * 去掉页面资源里图形对象（图片、表单 XObject）的关联文件；只看页面直接引用的一层
     */
    private static void removeXObjectAssociatedFiles(PDPage page, Map<String, Integer> counts) {
        COSBase resources = page.getCOSObject().getDictionaryObject(COSName.RESOURCES);
        COSBase xObjects = resources instanceof COSDictionary ? ((COSDictionary) resources).getDictionaryObject(COSName.XOBJECT) : null;
        if (!(xObjects instanceof COSDictionary)) {
            return;
        }
        for (COSName name : ((COSDictionary) xObjects).keySet()) {
            COSBase xObject = ((COSDictionary) xObjects).getDictionaryObject(name);
            if (xObject instanceof COSDictionary) {
                removeAssociatedFiles((COSDictionary) xObject, counts);
            }
        }
    }

    /**
     * 书签：逐项（含子书签，防环）把跳转本文档的 GoTo 动作改为目标，其余动作（脚本、外链、打开文件等）去掉
     */
    private static void sanitizeOutlines(COSDictionary catalogDict, Map<String, Integer> counts) {
        COSBase outlines = catalogDict.getDictionaryObject(COSName.OUTLINES);
        if (!(outlines instanceof COSDictionary)) {
            return;
        }
        Set<COSDictionary> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        Deque<COSDictionary> pending = new ArrayDeque<>();
        pushOutline(pending, ((COSDictionary) outlines).getDictionaryObject(COSName.FIRST));
        while (!pending.isEmpty()) {
            COSDictionary item = pending.pop();
            if (!visited.add(item)) {
                continue;
            }
            COSBase action = item.getDictionaryObject(COSName.A);
            if (action != null) {
                COSBase destination = action instanceof COSDictionary
                        && GO_TO.equals(((COSDictionary) action).getCOSName(COSName.S))
                        ? ((COSDictionary) action).getDictionaryObject(COSName.D) : null;
                if (destination != null && !item.containsKey(COSName.DEST)) {
                    item.setItem(COSName.DEST, destination);
                } else if (destination == null) {
                    increment(counts, "REMOVED_OUTLINE_ACTIONS", 1);
                }
                item.removeItem(COSName.A);
            }
            pushOutline(pending, item.getDictionaryObject(COSName.FIRST));
            pushOutline(pending, item.getDictionaryObject(COSName.NEXT));
        }
    }

    private static void pushOutline(Deque<COSDictionary> pending, COSBase item) {
        if (item instanceof COSDictionary) {
            pending.push((COSDictionary) item);
        }
    }

    private static void sanitizeAnnotations(PDPage page, Map<String, Integer> counts) {
        List<PDAnnotation> annotations;
        try {
            annotations = page.getAnnotations();
        } catch (IOException ex) {
            // 注释读不了：整个去掉，不保留无法检查的内容
            page.getCOSObject().removeItem(COSName.ANNOTS);
            increment(counts, "REMOVED_ANNOTATIONS", 1);
            return;
        }
        if (annotations.isEmpty()) {
            return;
        }
        List<PDAnnotation> kept = new ArrayList<>();
        for (PDAnnotation annotation : annotations) {
            if (REMOVED_ANNOTATION_SUBTYPES.contains(annotation.getSubtype())) {
                increment(counts, "REMOVED_ANNOTATIONS", 1);
                continue;
            }
            COSDictionary dict = annotation.getCOSObject();
            if (dict.containsKey(COSName.A) || dict.containsKey(COSName.AA)) {
                dict.removeItem(COSName.A);
                dict.removeItem(COSName.AA);
                increment(counts, "REMOVED_ANNOTATION_ACTIONS", 1);
            }
            removeAssociatedFiles(dict, counts);
            if (AjPdfWriter.isVisibleAnnotation(annotation) && annotation.getNormalAppearanceStream() == null) {
                increment(counts, "ANNOTATIONS_WITHOUT_APPEARANCE", 1);
            }
            kept.add(annotation);
        }
        if (kept.isEmpty()) {
            // 全部去掉：PDFBox 3 的 setAnnotations 不接受 null
            page.getCOSObject().removeItem(COSName.ANNOTS);
        } else if (kept.size() != annotations.size()) {
            page.setAnnotations(kept);
        }
    }

    private static void increment(Map<String, Integer> counts, String code, int count) {
        counts.merge(code, count, Integer::sum);
    }

    private static String message(String code, int count) {
        switch (code) {
            case "DECRYPTED":
                return "去掉了 PDF 的权限密码（加密）";
            case "REMOVED_OPEN_ACTION":
                return "去掉了打开文档时执行的动作";
            case "REMOVED_ADDITIONAL_ACTIONS":
                return "去掉了 " + count + " 处文档、页面的附加动作";
            case "REMOVED_JAVASCRIPT":
                return "去掉了文档里的 JavaScript 脚本";
            case "REMOVED_EMBEDDED_FILES":
                return "去掉了文档里的嵌入附件";
            case "REMOVED_XFA":
                return "去掉了 XFA 动态表单";
            case "REMOVED_MULTIMEDIA":
                return "去掉了文档里的多媒体播放内容";
            case "REMOVED_OUTLINE_ACTIONS":
                return "去掉了 " + count + " 个书签上的动作（脚本、外部链接等），书签保留";
            case "FLATTENED_FORM":
                return "把 " + count + " 个表单域拍平成静态内容，不能再填写";
            case "REMOVED_FORM":
                return "表单拍平失败，去掉了表单（" + count + " 个表单域），其中填写的内容不再显示";
            case "ANNOTATIONS_WITHOUT_APPEARANCE":
                return "有 " + count + " 个注释（如便笺）没有外观，导出的 PDF 里不显示";
            case "REMOVED_ANNOTATIONS":
                return "去掉了 " + count + " 个链接、表单控件、多媒体或附件注释";
            case "REMOVED_ANNOTATION_ACTIONS":
                return "去掉了 " + count + " 个注释上的动作，注释外观保留";
            default:
                return code;
        }
    }

}
