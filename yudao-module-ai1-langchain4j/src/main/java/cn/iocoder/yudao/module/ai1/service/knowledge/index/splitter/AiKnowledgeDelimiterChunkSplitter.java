package cn.iocoder.yudao.module.ai1.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 分隔符分段器：按单个字面量分隔符做一级切分（允许真实换行，不对分隔符做 trim），分隔符本身不保留
 *
 * @author 芋道源码
 */
public class AiKnowledgeDelimiterChunkSplitter {

    /**
     * 按分隔符一级切分，丢弃空白段
     *
     * @param text      文本
     * @param delimiter 分隔符字面量
     * @return 分段
     */
    public static List<String> split(String text, String delimiter) {
        List<String> pieces = new ArrayList<>();
        if (StrUtil.isEmpty(text)) {
            return pieces;
        }
        // 1. 没有分隔符：整体作为一段
        if (StrUtil.isEmpty(delimiter)) {
            pieces.add(StrUtil.trim(text));
            return pieces;
        }
        // 2. 逐个查找分隔符，取分隔符之间的内容；空白段丢弃，分隔符本身不保留
        int start = 0;
        while (true) {
            int index = text.indexOf(delimiter, start);
            String piece = index < 0 ? text.substring(start) : text.substring(start, index);
            if (StrUtil.isNotBlank(piece)) {
                pieces.add(StrUtil.trim(piece));
            }
            if (index < 0) {
                break;
            }
            start = index + delimiter.length();
        }
        return pieces;
    }

}
