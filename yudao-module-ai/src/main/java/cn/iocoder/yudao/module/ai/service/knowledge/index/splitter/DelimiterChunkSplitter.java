package cn.iocoder.yudao.module.ai.service.knowledge.index.splitter;

import cn.hutool.core.util.StrUtil;

import java.util.ArrayList;
import java.util.List;

/**
 * 分隔符分段器：按单个字面量分隔符做一级切分（允许真实换行，不对分隔符做 trim），分隔符本身不保留
 *
 * @author 芋道源码
 */
public class DelimiterChunkSplitter {

    /**
     * 按分隔符一级切分，丢弃空白段
     *
     * @param text      文本
     * @param delimiter 分隔符字面量
     * @return 分段
     */
    // TODO @AI：方法内注释；
    public static List<String> split(String text, String delimiter) {
        List<String> pieces = new ArrayList<>();
        if (StrUtil.isEmpty(text)) {
            return pieces;
        }
        if (StrUtil.isEmpty(delimiter)) {
            pieces.add(text.strip());
            return pieces;
        }
        int start = 0;
        while (true) {
            int index = text.indexOf(delimiter, start);
            String piece = index < 0 ? text.substring(start) : text.substring(start, index);
            if (StrUtil.isNotBlank(piece)) {
                pieces.add(piece.strip());
            }
            if (index < 0) {
                break;
            }
            start = index + delimiter.length();
        }
        return pieces;
    }

}
