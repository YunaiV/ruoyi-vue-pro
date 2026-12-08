package cn.iocoder.yudao.module.ai1.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.ai1.dal.dataobject.session.AiSessionMessageDO;
import cn.iocoder.yudao.module.ai1.enums.session.AiSessionMessagePartTypeEnum;

import java.util.*;
import java.util.stream.Collectors;

// TODO @AI：一些脱敏啥的，都去掉，过度了！！！
/**
 * AI 会话消息的工具类：正文派生、展示数据的截断与脱敏
 *
 * @author 芋道源码
 */
public class AiSessionUtils {

    /**
     * 工具入参中，单个字符串值的最大长度
     */
    static final int INPUT_STRING_MAX_LENGTH = 256;
    /**
     * 工具入参的最大嵌套层数
     */
    static final int INPUT_MAX_DEPTH = 3;
    /**
     * 工具入参中，列表的最大项数
     */
    static final int INPUT_LIST_MAX_SIZE = 20;
    /**
     * 工具入参按插入顺序累计的最大字符数
     */
    static final int INPUT_TOTAL_MAX_LENGTH = 2000;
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
     * 工具入参展示：敏感键的值统一替换成的打码文本
     */
    private static final String MASK = "******";
    /**
     * 工具入参展示：累计字符数用尽后，提示省略参数个数的键
     */
    private static final String OMITTED_KEY = "_omitted";
    /**
     * 工具入参展示：入参不是 JSON 对象时，存放截断后原文的键
     */
    private static final String RAW_KEY = "_raw";
    /**
     * 截断、省略时的提示
     *
     * 1. ELLIPSIS：超过嵌套层数的对象、列表，以及超长字符串的末尾
     * 2. TRUNCATED_FORMAT：正文截断，占位符为原长
     * 3. OMITTED_ITEMS_FORMAT：列表超过保留项数或累计字符数用尽，占位符为省略的项数
     * 4. OMITTED_ARGS_FORMAT：累计字符数用尽后剩余的参数，占位符为省略的参数个数
     */
    private static final String ELLIPSIS = "…";
    private static final String TRUNCATED_FORMAT = ELLIPSIS + "（已截断，原长 {} 字符）";
    private static final String OMITTED_ITEMS_FORMAT = ELLIPSIS + "（省略 {} 项）";
    private static final String OMITTED_ARGS_FORMAT = "已省略 {} 个参数";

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
    // TODO @AI：CollectionUtils 简化下这个？
    public static String getText(List<AiSessionMessageDO.Part> parts) {
        if (CollUtil.isEmpty(parts)) {
            return "";
        }
        return parts.stream()
                .filter(part -> AiSessionMessagePartTypeEnum.isText(part.getType()) && StrUtil.isNotEmpty(part.getText()))
                .map(AiSessionMessageDO.Part::getText)
                .collect(Collectors.joining(TEXT_SEPARATOR));
    }

    /**
     * 获得上下文摘要消息的压缩记录：取第一个 compaction 分块
     *
     * @param parts 内容分块
     * @return 压缩记录；不是摘要消息或缺少分块时返回 null
     */
    public static AiSessionMessageDO.Compaction getCompaction(List<AiSessionMessageDO.Part> parts) {
        if (CollUtil.isEmpty(parts)) {
            return null;
        }
        return parts.stream()
                .filter(part -> AiSessionMessagePartTypeEnum.isCompaction(part.getType()) && part.getCompaction() != null)
                .map(AiSessionMessageDO.Part::getCompaction).findFirst().orElse(null);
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
     * 把工具入参转换为展示用的 JSON 对象：脱敏、有上限，始终是合法的 JSON 对象
     *
     * @param toolInput 工具入参原文
     * @return 展示用的入参
     */
    public static Map<String, Object> sanitizeToolInput(String toolInput) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (StrUtil.isBlank(toolInput)) {
            return result;
        }
        // 1. 解析为 JSON 对象；不是 JSON 对象时，截断后放在 _raw 中
        Map<String, Object> args;
        try {
            args = JsonUtils.parseMap(toolInput);
        } catch (Exception e) {
            args = null;
        }
        if (args == null) {
            result.put(RAW_KEY, StrUtil.maxLength(toolInput, INPUT_STRING_MAX_LENGTH));
            return result;
        }
        // 2. 按插入顺序逐个脱敏、截断；累计字符数用尽后，剩余参数只计数
        int[] budget = {INPUT_TOTAL_MAX_LENGTH};
        int omitted = 0;
        for (Map.Entry<String, Object> entry : args.entrySet()) {
            if (budget[0] <= 0) {
                omitted++;
                continue;
            }
            Object value = sanitizeValue(entry.getKey(), entry.getValue(), 1, budget);
            result.put(entry.getKey(), value);
        }
        // 3. 提示省略的参数个数
        if (omitted > 0) {
            result.put(OMITTED_KEY, StrUtil.format(OMITTED_ARGS_FORMAT, omitted));
        }
        return result;
    }

    /**
     * 脱敏、截断单个入参值，并扣减累计字符数
     *
     * @param key    参数名；列表项为 null，不做敏感键判断
     * @param value  参数值
     * @param depth  当前的嵌套层数，从 1 开始
     * @param budget 剩余的累计字符数，使用数组以便递归中扣减
     * @return 展示用的值
     */
    @SuppressWarnings("unchecked")
    private static Object sanitizeValue(String key, Object value, int depth, int[] budget) {
        // 情况一：敏感键（复用通用的敏感键判定），打码
        if (AiSanitizerUtils.isSensitiveKey(key)) {
            budget[0] -= MASK.length();
            return MASK;
        }
        // 情况二：空、数字、布尔，原样保留
        if (value == null || value instanceof Number || value instanceof Boolean) {
            budget[0] -= String.valueOf(value).length();
            return value;
        }
        // 情况三：对象，超过嵌套层数时省略，否则递归处理，累计字符数用尽后不再追加
        if (value instanceof Map) {
            if (depth >= INPUT_MAX_DEPTH) {
                return ELLIPSIS;
            }
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<String, Object> entry : ((Map<String, Object>) value).entrySet()) {
                if (budget[0] <= 0) {
                    break;
                }
                result.put(entry.getKey(), sanitizeValue(entry.getKey(), entry.getValue(), depth + 1, budget));
            }
            return result;
        }
        // 情况四：列表，超过嵌套层数时省略，最多保留 INPUT_LIST_MAX_SIZE 项，剩余项只提示个数
        if (value instanceof Collection) {
            if (depth >= INPUT_MAX_DEPTH) {
                return ELLIPSIS;
            }
            List<Object> list = new ArrayList<>();
            int index = 0;
            Collection<Object> collection = (Collection<Object>) value;
            for (Object item : collection) {
                if (index >= INPUT_LIST_MAX_SIZE || budget[0] <= 0) {
                    list.add(StrUtil.format(OMITTED_ITEMS_FORMAT, collection.size() - index));
                    break;
                }
                list.add(sanitizeValue(null, item, depth + 1, budget));
                index++;
            }
            return list;
        }
        // 情况五：其它按字符串处理，超长截断
        String text = String.valueOf(value);
        if (text.length() > INPUT_STRING_MAX_LENGTH) {
            text = text.substring(0, INPUT_STRING_MAX_LENGTH) + ELLIPSIS;
        }
        budget[0] -= text.length();
        return text;
    }

}
