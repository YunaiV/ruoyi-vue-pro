package cn.iocoder.yudao.module.ai1.framework.ai.core.token;

import cn.hutool.core.util.StrUtil;
import com.knuddels.jtokkit.Encodings;
import com.knuddels.jtokkit.api.Encoding;
import com.knuddels.jtokkit.api.EncodingType;
import com.knuddels.jtokkit.api.IntArrayList;

/**
 * Token 数的估算：基于 JTokkit 的 cl100k_base 编码，不依赖 AI 框架
 *
 * 与具体模型的分词器不一定一致，只用于分段大小、用量的估算
 *
 * @author 芋道源码
 */
public class AiTokenCountEstimator {

    private final Encoding encoding = Encodings.newLazyEncodingRegistry().getEncoding(EncodingType.CL100K_BASE);

    /**
     * 估算文本的 Token 数
     *
     * @param text 文本
     * @return Token 数；文本为空时为 0
     */
    public int estimate(String text) {
        return StrUtil.isEmpty(text) ? 0 : encoding.countTokens(text);
    }

    /**
     * 文本编码为 Token
     */
    public IntArrayList encode(String text) {
        return encoding.encode(text);
    }

    /**
     * Token 解码为文本
     */
    public String decode(IntArrayList tokens) {
        return encoding.decode(tokens);
    }

}
