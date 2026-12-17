package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;

/**
 * AI 会话消息的工具类：正文派生、展示数据的截断
 *
 * @author 芋道源码
 */
public class AiSessionUtils {

    /**
     * 工具入参中，单个字符串值的最大长度
     */
    static final int INPUT_STRING_MAX_LENGTH = 256;
    /**
     * 工具结果的最大展示长度
     */
    public static final int OUTPUT_MAX_LENGTH = 4000;
    /**
     * 错误信息的最大长度
     */
    public static final int ERROR_MAX_LENGTH = 500;
    /**
     * 工具标题的最大长度
     */
    public static final int TITLE_MAX_LENGTH = 100;

    /**
     * 内容分块编号的前缀：编号为前缀 + 消息内的序号，例如说 p1、p2
     */
    public static final String PART_ID_PREFIX = "p";

    /**
     * 工具入参展示：入参不是 JSON 对象时，存放截断后原文的键
     */
    private static final String RAW_KEY = "_raw";
    /**
     * 正文截断的提示，占位符为原长
     */
    private static final String TRUNCATED_FORMAT = "…（已截断，原长 {} 字符）";

    /**
     * 正文分块之间的分隔
     */
    private static final String TEXT_SEPARATOR = "\n\n";

    /**
     * 获得消息正文：只取 text 分块，用于历史回放、复制、记忆归档
     *
     * @param parts 内容分块
     * @return 正文
     */
    public static String getText(List<AiSessionMessageDO.Part> parts) {
        List<String> texts = convertList(parts, AiSessionMessageDO.Part::getText,
                part -> AiSessionMessagePartTypeEnum.isText(part.getType()) && StrUtil.isNotEmpty(part.getText()));
        return String.join(TEXT_SEPARATOR, texts);
    }

    /**
     * 获得上下文摘要消息的压缩记录：取第一个 compaction 分块
     *
     * @param parts 内容分块
     * @return 压缩记录；不是摘要消息或缺少分块时返回 null
     */
    public static AiSessionMessageDO.Compaction getCompaction(List<AiSessionMessageDO.Part> parts) {
        return findFirst(parts, part -> AiSessionMessagePartTypeEnum.isCompaction(part.getType())
                && part.getCompaction() != null, AiSessionMessageDO.Part::getCompaction);
    }

    /**
     * 构建上下文摘要消息的内容分块：正文分块 + 压缩记录分块
     *
     * @param text       摘要正文
     * @param compaction 压缩记录
     * @return 内容分块列表
     */
    public static List<AiSessionMessageDO.Part> buildCompactSummaryParts(String text, AiSessionMessageDO.Compaction compaction) {
        List<AiSessionMessageDO.Part> parts = buildTextParts(text);
        parts.add(AiSessionMessageDO.Part.builder().id(PART_ID_PREFIX + 2)
                .type(AiSessionMessagePartTypeEnum.COMPACTION.getType()).compaction(compaction).build());
        return parts;
    }

    /**
     * 构建单个正文分块，用于用户消息
     *
     * @param text 正文
     * @return 内容分块列表
     */
    public static List<AiSessionMessageDO.Part> buildTextParts(String text) {
        List<AiSessionMessageDO.Part> parts = new ArrayList<>(1);
        parts.add(AiSessionMessageDO.Part.builder().id(PART_ID_PREFIX + 1)
                .type(AiSessionMessagePartTypeEnum.TEXT.getType()).text(text).build());
        return parts;
    }

    /**
     * 截断文本，并在末尾追加原长度提示
     *
     * @param text      文本
     * @param maxLength 最大长度
     * @return 截断后的文本
     */
    public static String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + StrUtil.format(TRUNCATED_FORMAT, text.length());
    }

    /**
     * 把工具入参解析为展示用的 JSON 对象：凭据脱敏，超长的字符串参数截断
     *
     * 展示用的入参会落库，管理端可查看任意用户的会话，所以密钥、令牌等不能原样保留
     *
     * @param toolInput 工具入参原文
     * @return 展示用的入参；不是 JSON 对象时，脱敏、截断后的原文放在 _raw 中
     */
    public static Map<String, Object> parseToolInput(String toolInput) {
        if (StrUtil.isBlank(toolInput)) {
            return new LinkedHashMap<>();
        }
        Map<String, Object> args = JsonUtils.parseMap(toolInput);
        if (args == null) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put(RAW_KEY, StrUtil.maxLength(AiSanitizerUtils.sanitizeText(toolInput), INPUT_STRING_MAX_LENGTH));
            return result;
        }
        Map<String, Object> result = AiSanitizerUtils.sanitizeMetadata(args);
        result.replaceAll((key, value) -> value instanceof String
                ? StrUtil.maxLength((String) value, INPUT_STRING_MAX_LENGTH) : value);
        return result;
    }

}
