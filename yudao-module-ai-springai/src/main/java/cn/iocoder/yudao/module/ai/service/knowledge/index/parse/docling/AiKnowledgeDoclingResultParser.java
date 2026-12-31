package cn.iocoder.yudao.module.ai.service.knowledge.index.parse.docling;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai.service.knowledge.index.bo.AiKnowledgeDocumentParseRespBO;
import com.fasterxml.jackson.databind.JsonNode;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Docling 转换结果解析：把 /v1/result 的 md_content 与 json_content（DoclingDocument）转为知识库解析结果
 *
 * 图片按文档阅读顺序取（遍历 body 的 children），同时记录页码、图注和所属章节标题。
 * Markdown 中内嵌的 base64 图片与图片占位注释会被移除，图片单独走图片表。
 *
 * 图片数据的来源，按顺序：
 * 1. picture.image.uri 为 data URI（或 http 地址）：直接使用
 * 2. 否则按 picture 自身的 prov（页码 + bbox）从该页的内嵌页面图中裁剪：docling-serve 1.21 的 embedded 模式
 *    不再返回 picture.image，只返回页面图；按坐标裁剪不依赖 Markdown 中图片的顺序，不会把图片配错图元
 * 3. 都没有（例如占位模式、引用模式的相对文件名且没有页面图）：跳过
 *
 * @author 芋道源码
 */
public class AiKnowledgeDoclingResultParser {

    /**
     * Markdown 中内嵌的 base64 图片：![xxx](data:...)
     */
    private static final Pattern EMBEDDED_IMAGE = Pattern.compile("!\\[[^\\]]*]\\(data:[^)]*\\)");
    /**
     * Markdown 中的图片占位注释：<!-- image -->
     */
    private static final Pattern IMAGE_PLACEHOLDER = Pattern.compile("<!--\\s*image\\s*-->");
    /**
     * 从页面图裁剪出的图片类型
     */
    private static final String PNG_MIME_TYPE = "image/png";
    /**
     * data URI：分组 1 为 MIME 类型，分组 2 为 base64 内容
     */
    private static final Pattern DATA_URI = Pattern.compile("^data:([\\w./+-]+);base64,(.+)$", Pattern.DOTALL);
    /**
     * 图注：「图 5 合格证列表」「图5：xxx」「Figure 2-1. xxx」
     */
    private static final Pattern CAPTION = Pattern.compile(
            "^\\s*((?:图|Figure|Fig\\.?)\\s*\\d+(?:[-－.．]\\d+)*)\\s*[:：.、．\\s]*(.*)$", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);

    /**
     * 遍历 body/groups 的最大嵌套深度
     */
    private static final int MAX_WALK_DEPTH = 64;

    /**
     * 解析结果
     *
     * @param result /v1/result/{task_id} 的根节点
     * @return 解析结果，parseSnapshot 由调用方补充
     */
    public static AiKnowledgeDocumentParseRespBO parse(JsonNode result) {
        // 1. 正文：优先纯文本，没有时用清理后的 Markdown
        JsonNode document = result.path("document");
        String md = cleanMarkdown(document.path("md_content").asText(""));
        JsonNode json = readJson(document.path("json_content"));

        AiKnowledgeDocumentParseRespBO bo = new AiKnowledgeDocumentParseRespBO();
        bo.setMdContent(md);
        String text = document.path("text_content").asText("");
        bo.setContent(StrUtil.isNotBlank(text) ? text : md);

        // 2. 引擎元数据：只保留有值的项
        Map<String, Object> metadata = new LinkedHashMap<>();
        metadata.put("filename", document.path("filename").asText(null));
        metadata.put("status", result.path("status").asText(null));
        if (result.hasNonNull("processing_time")) {
            metadata.put("processingTime", result.get("processing_time").asDouble());
        }
        // 3. DoclingDocument：版本信息、页数、元素数与图片
        if (json != null) {
            metadata.put("name", json.path("name").asText(null));
            metadata.put("schemaName", json.path("schema_name").asText(null));
            metadata.put("version", json.path("version").asText(null));
            metadata.put("mimetype", json.path("origin").path("mimetype").asText(null));
            bo.setPageCount(json.path("pages").isObject() ? json.path("pages").size() : null);
            JsonNode texts = json.path("texts");
            JsonNode tables = json.path("tables");
            JsonNode pictures = json.path("pictures");
            bo.setTableCount(tables.size());
            bo.setElementCount(texts.size() + tables.size() + pictures.size());
            bo.setImages(extractImages(json));
        }
        metadata.values().removeIf(StrUtil::isBlankIfStr);
        bo.setEngineMetadata(metadata);
        return bo;
    }

    /**
     * 移除内嵌 base64 图片和图片占位注释
     */
    static String cleanMarkdown(String md) {
        String cleaned = EMBEDDED_IMAGE.matcher(md).replaceAll("");
        cleaned = IMAGE_PLACEHOLDER.matcher(cleaned).replaceAll("");
        return cleaned.replaceAll("\n{3,}", "\n\n").trim();
    }

    /**
     * 读取 json_content：docling-serve 可能直接返回对象，也可能返回 JSON 字符串
     *
     * @param node json_content 节点
     * @return DoclingDocument；缺失、为空或不是合法的 JSON 时返回 null
     */
    private static JsonNode readJson(JsonNode node) {
        if (node.isTextual()) {
            return JsonUtils.parseTreeQuietly(StrUtil.trim(node.asText()));
        }
        return node.isObject() ? node : null;
    }

    // ========== 图片 ==========

    /**
     * 按文档阅读顺序提取图片，并按提取顺序从 1 开始编排序号
     *
     * @param json DoclingDocument
     * @return 图片列表；无法取到图片数据的图元会被跳过
     */
    static List<AiKnowledgeDocumentParseRespBO.Image> extractImages(JsonNode json) {
        JsonNode pictures = json.path("pictures");
        List<AiKnowledgeDocumentParseRespBO.Image> images = new ArrayList<>();
        if (!pictures.isArray() || pictures.isEmpty()) {
            return images;
        }
        // 1. 遍历 body，按阅读顺序取图片，并记录所属章节
        Set<Integer> visited = new HashSet<>();
        String[] section = new String[1];
        PageImageCache pageImages = new PageImageCache();
        walk(json, json.path("body"), section, visited, new HashSet<>(), 0, images, pageImages);
        // 2. body 没有引用到的图片，按数组顺序补在最后
        for (int i = 0; i < pictures.size(); i++) {
            if (!visited.contains(i)) {
                images.add(toImage(json, pictures.get(i), null, pageImages));
            }
        }
        // 3. 去掉取不到数据的图片，再编排序号
        images.removeIf(Objects::isNull);
        for (int i = 0; i < images.size(); i++) {
            images.get(i).setSort(i + 1);
        }
        return images;
    }

    /**
     * 递归遍历节点的 children，按阅读顺序收集图片
     *
     * @param json          DoclingDocument，用于解析 $ref
     * @param node          当前节点：body 或 groups 等容器
     * @param section       当前所属的章节标题，遇到标题时更新；用数组以便递归中修改
     * @param visited       已收集的图片下标
     * @param visitedGroups 已进入的容器引用，防止自引用、环引用
     * @param depth         当前的嵌套深度
     * @param images        收集到的图片
     * @param pageImages    页面图缓存
     */
    private static void walk(JsonNode json, JsonNode node, String[] section, Set<Integer> visited,
                             Set<String> visitedGroups, int depth, List<AiKnowledgeDocumentParseRespBO.Image> images,
                             PageImageCache pageImages) {
        if (depth > MAX_WALK_DEPTH) {
            return; // 嵌套过深，防止畸形结果导致栈溢出
        }
        for (JsonNode child : node.path("children")) {
            String ref = child.path("$ref").asText("");
            JsonNode target = resolve(json, ref);
            if (target == null) {
                continue;
            }
            // 情况一：文本，标题类更新当前章节
            if (ref.startsWith("#/texts/")) {
                String label = target.path("label").asText("");
                if ("section_header".equals(label) || "title".equals(label)) {
                    section[0] = StrUtil.trimToNull(target.path("text").asText(null));
                }
            // 情况二：图片，同一张只收集一次
            } else if (ref.startsWith("#/pictures/")) {
                String indexStr = ref.substring("#/pictures/".length());
                if (!indexStr.matches("\\d{1,9}")) {
                    continue;
                }
                int index = Integer.parseInt(indexStr);
                if (visited.add(index)) {
                    images.add(toImage(json, target, section[0], pageImages));
                }
            // 情况三：其它容器，递归进入
            } else if (visitedGroups.add(ref)) { // 每个容器只进入一次，自引用/环引用直接跳过
                walk(json, target, section, visited, visitedGroups, depth + 1, images, pageImages); // groups 等容器
            }
        }
    }

    /**
     * 解析 DoclingDocument 内部的 JSON 指针引用，例如说 #/texts/3、#/pictures/0
     *
     * @param json DoclingDocument
     * @param ref  引用
     * @return 引用的节点；不是内部引用或路径不存在时返回 null
     */
    private static JsonNode resolve(JsonNode json, String ref) {
        if (!ref.startsWith("#/")) {
            return null;
        }
        // 逐段下钻：数组按下标，对象按字段名
        JsonNode current = json;
        for (String part : ref.substring(2).split("/")) {
            current = current.isArray() && part.matches("\\d+") ? current.get(Integer.parseInt(part)) : current.get(part);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    /**
     * 把图元转换为图片：取图片数据，并补充页码、图注与所属章节
     *
     * @param json       DoclingDocument
     * @param picture    图元
     * @param section    所属的章节标题
     * @param pageImages 页面图缓存
     * @return 图片；取不到图片数据时返回 null
     */
    private static AiKnowledgeDocumentParseRespBO.Image toImage(JsonNode json, JsonNode picture, String section,
                                                    PageImageCache pageImages) {
        // 1. 图片数据
        String uri = picture.path("image").path("uri").asText("");
        Matcher matcher = DATA_URI.matcher(uri);
        AiKnowledgeDocumentParseRespBO.Image image = new AiKnowledgeDocumentParseRespBO.Image();
        if (matcher.matches()) {
            // 情况一：图元自带内嵌图片
            try {
                image.setBytes(Base64.getMimeDecoder().decode(matcher.group(2))).setMimeType(matcher.group(1));
            } catch (IllegalArgumentException ex) {
                return null; // 损坏的 base64，跳过这一张
            }
        } else if (StrUtil.startWithAnyIgnoreCase(uri, "http://", "https://")) {
            // 情况二：图元自带远程地址
            image.setUrl(uri).setMimeType(picture.path("image").path("mimetype").asText(null));
        } else {
            // 情况三：按图元的页码与坐标，从页面图裁剪；没有页面图时跳过（例如占位模式）
            byte[] cropped = cropFromPage(json, picture, pageImages);
            if (cropped == null) {
                return null;
            }
            image.setBytes(cropped).setMimeType(PNG_MIME_TYPE);
        }
        // 2. 页码：取第一个 prov
        JsonNode prov = picture.path("prov");
        if (prov.isArray() && !prov.isEmpty() && prov.get(0).hasNonNull("page_no")) {
            image.setPageNo(prov.get(0).get("page_no").asInt());
        }
        // 3. 图注：多段拼接，并拆出图号、图题
        List<String> captions = new ArrayList<>();
        for (JsonNode captionRef : picture.path("captions")) {
            JsonNode caption = resolve(json, captionRef.path("$ref").asText(""));
            if (caption != null && StrUtil.isNotBlank(caption.path("text").asText())) {
                captions.add(caption.path("text").asText().trim());
            }
        }
        if (!captions.isEmpty()) {
            String caption = String.join(" ", captions);
            image.setCaption(caption);
            String[] split = splitCaption(caption);
            image.setFigureNo(split[0]).setFigureTitle(split[1]);
        }
        image.setSectionTitle(section);
        return image;
    }

    /**
     * 按图元第一个 prov 的页码、bbox，从该页的内嵌页面图裁剪出图片
     *
     * bbox 的单位与 pages.{页码}.size 相同（PDF 点），按页面图像素尺寸换算；coord_origin 为 BOTTOMLEFT 时 y 轴翻转
     *
     * @return PNG 字节；缺少页码、坐标或页面图，或坐标越界时返回 null
     */
    static byte[] cropFromPage(JsonNode json, JsonNode picture, PageImageCache pageImages) {
        // 1.1 图元的页码与坐标
        JsonNode prov = picture.path("prov").path(0);
        JsonNode bbox = prov.path("bbox");
        if (!prov.hasNonNull("page_no") || !bbox.hasNonNull("l") || !bbox.hasNonNull("t")
                || !bbox.hasNonNull("r") || !bbox.hasNonNull("b")) {
            return null;
        }
        // 1.2 页面尺寸与页面图
        String pageNo = prov.get("page_no").asText();
        JsonNode page = json.path("pages").path(pageNo);
        double pageWidth = page.path("size").path("width").asDouble(0);
        double pageHeight = page.path("size").path("height").asDouble(0);
        if (pageWidth <= 0 || pageHeight <= 0) {
            return null;
        }
        BufferedImage pageImage = pageImages.get(pageNo, page.path("image").path("uri").asText(""));
        if (pageImage == null) {
            return null;
        }

        // 2. 换算为像素坐标，并限制在页面图范围内
        double scaleX = pageImage.getWidth() / pageWidth;
        double scaleY = pageImage.getHeight() / pageHeight;
        double left = Math.min(bbox.get("l").asDouble(), bbox.get("r").asDouble());
        double right = Math.max(bbox.get("l").asDouble(), bbox.get("r").asDouble());
        double top = bbox.get("t").asDouble();
        double bottom = bbox.get("b").asDouble();
        if (StrUtil.equalsIgnoreCase("BOTTOMLEFT", bbox.path("coord_origin").asText(""))) {
            top = pageHeight - top;
            bottom = pageHeight - bottom;
        }
        int x = Math.max(0, (int) Math.floor(left * scaleX));
        int y = Math.max(0, (int) Math.floor(Math.min(top, bottom) * scaleY));
        int x2 = Math.min(pageImage.getWidth(), (int) Math.ceil(right * scaleX));
        int y2 = Math.min(pageImage.getHeight(), (int) Math.ceil(Math.max(top, bottom) * scaleY));
        if (x2 - x < 1 || y2 - y < 1) {
            return null;
        }

        // 3. 裁剪并编码为 PNG
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(pageImage.getSubimage(x, y, x2 - x, y2 - y), "png", out)) {
                return null;
            }
            return out.toByteArray();
        } catch (IOException | RuntimeException ex) {
            return null;
        }
    }

    /**
     * 页面图缓存：同一页的多张图只解码一次；只保留最近一页，避免多页大图同时驻留内存
     */
    static class PageImageCache {

        /**
         * 缓存的页码
         */
        private String pageNo;
        /**
         * 缓存的页面图；解码失败时为 null，同一页不再重试
         */
        private BufferedImage image;

        /**
         * 获得页面图
         *
         * @param pageNo 页码
         * @param uri    页面图的地址，只支持 data URI
         * @return 页面图；不是内嵌图片或解码失败时返回 null
         */
        BufferedImage get(String pageNo, String uri) {
            // 命中最近一页，直接返回
            if (pageNo.equals(this.pageNo)) {
                return image;
            }
            // 换页时解码，并替换掉上一页
            this.pageNo = pageNo;
            this.image = decode(uri);
            return image;
        }

        /**
         * 解码 data URI 形式的页面图
         *
         * @param uri 页面图的地址
         * @return 页面图；不是 data URI 或解码失败时返回 null
         */
        private static BufferedImage decode(String uri) {
            Matcher matcher = DATA_URI.matcher(uri);
            if (!matcher.matches()) {
                return null; // 不是内嵌的页面图（例如引用模式的文件名）
            }
            try {
                return ImageIO.read(new ByteArrayInputStream(Base64.getMimeDecoder().decode(matcher.group(2))));
            } catch (IOException | RuntimeException ex) {
                return null; // 损坏的页面图，这一页的图片跳过
            }
        }

    }

    /**
     * 从图注拆出图号和图题；识别不出时均为 null
     *
     * @return [figureNo, figureTitle]
     */
    public static String[] splitCaption(String caption) {
        if (StrUtil.isBlank(caption)) {
            return new String[]{null, null};
        }
        Matcher matcher = CAPTION.matcher(caption.trim());
        if (!matcher.matches()) {
            return new String[]{null, null};
        }
        return new String[]{StrUtil.trimToNull(matcher.group(1)), StrUtil.trimToNull(matcher.group(2))};
    }

}
