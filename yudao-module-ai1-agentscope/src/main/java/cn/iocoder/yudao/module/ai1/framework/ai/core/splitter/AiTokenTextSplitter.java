package cn.iocoder.yudao.module.ai1.framework.ai.core.splitter;

import cn.iocoder.yudao.module.ai1.framework.ai.core.token.AiTokenCountEstimator;
import com.knuddels.jtokkit.api.IntArrayList;

import java.util.ArrayList;
import java.util.List;

/**
 * 按 Token 数切分：每段最多 chunkSize 个 Token，不在标点处截断，保留换行
 *
 * @author 芋道源码
 */
public class AiTokenTextSplitter extends AiTextSplitter {

    /**
     * 有效分段的最小长度：去掉首尾空白后，不超过该长度的分段丢弃
     */
    private static final int MIN_CHUNK_LENGTH = 1;

    private static final AiTokenCountEstimator ESTIMATOR = new AiTokenCountEstimator();

    /**
     * 每段的最大 Token 数
     */
    private final int chunkSize;

    public AiTokenTextSplitter(int chunkSize) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("chunkSize 必须大于 0");
        }
        this.chunkSize = chunkSize;
    }

    @Override
    protected List<String> splitText(String text) {
        List<String> chunks = new ArrayList<>();
        if (text.trim().isEmpty()) {
            return chunks;
        }
        IntArrayList tokens = ESTIMATOR.encode(text);
        for (int start = 0; start < tokens.size(); start += chunkSize) {
            int end = Math.min(start + chunkSize, tokens.size());
            IntArrayList chunk = new IntArrayList(end - start);
            for (int i = start; i < end; i++) {
                chunk.add(tokens.get(i));
            }
            String chunkText = ESTIMATOR.decode(chunk).trim();
            if (chunkText.length() > MIN_CHUNK_LENGTH) {
                chunks.add(chunkText);
            }
        }
        return chunks;
    }

}
