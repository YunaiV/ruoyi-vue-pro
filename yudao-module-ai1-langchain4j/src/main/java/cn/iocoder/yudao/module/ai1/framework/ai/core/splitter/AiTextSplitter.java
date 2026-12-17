package cn.iocoder.yudao.module.ai1.framework.ai.core.splitter;

import cn.hutool.core.util.StrUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 文本切分器的基类：把一段文本切成多个分段；不依赖 AI 框架
 *
 * @author 芋道源码
 */
public abstract class AiTextSplitter {

    /**
     * 切分文本
     *
     * @param text 文本
     * @return 分段，按原文顺序；文本为空时返回空列表
     */
    public List<String> split(String text) {
        if (StrUtil.isEmpty(text)) {
            return Collections.emptyList();
        }
        List<String> chunks = splitText(text);
        return chunks != null ? chunks : new ArrayList<>();
    }

    /**
     * 切分文本，由子类实现
     *
     * @param text 文本，不为空
     * @return 分段
     */
    protected abstract List<String> splitText(String text);

}
