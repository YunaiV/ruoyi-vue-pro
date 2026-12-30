package cn.iocoder.yudao.module.ai.service.knowledge.index.splitter;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.transformer.splitter.TextSplitter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// TODO DONE @AI：还有优化空间么？对了，方法是不是要 AI 开头噢？类名已加 AiKnowledge 前缀（原 MarkdownQaSplitter）；切分算法本轮没有改，不为改名重写
/**
 * Markdown QA 格式专用切片器
 *
 * <p>功能特点：
 * <ul>
 *   <li>识别二级标题（## ）作为问题标记</li>
 *   <li>短 QA 对保持完整（不超过 Token 限制）</li>
 *   <li>长答案智能切分，每个片段保留完整问题作为上下文</li>
 *   <li>支持自定义 Token 估算器</li>
 * </ul>
 *
 * @author runzhen
 */
@Slf4j
@SuppressWarnings("SizeReplaceableByIsEmpty")
public class AiKnowledgeMarkdownQaSplitter extends TextSplitter {

    /**
     * 二级标题正则：匹配 "## " 开头的行
     *
     * 只固定匹配一个空格/制表符，其余前导空白交给 (.+) 并在提取时 trim，避免两个量词重叠回溯
     */
    private static final Pattern H2_PATTERN = Pattern.compile("^##[ \t](.+)$", Pattern.MULTILINE);

    /**
     * 段落分隔符：双换行
     */
    private static final String PARAGRAPH_SEPARATOR = "\n\n";

    /**
     * 句子分隔符：在句末标点之后切分，标点、空白保留在句子中，不会丢失
     */
    private static final Pattern SENTENCE_PATTERN = Pattern.compile("(?<=[。！？.!?])");

    /**
     * 分段的最大 Token 数
     */
    private final int chunkSize;

    /**
     * Token 估算器（简单实现：中文按字符数，英文按单词数的 1.3 倍）
     */
    private final TokenEstimator tokenEstimator;

    public AiKnowledgeMarkdownQaSplitter(int chunkSize) {
        this.chunkSize = chunkSize;
        this.tokenEstimator = new SimpleTokenEstimator();
    }

    @Override
    protected List<String> splitText(String text) {
        if (StrUtil.isEmpty(text)) {
            return Collections.emptyList();
        }

        // 解析 QA 对
        List<QaPair> qaPairs = parseQaPairs(text);
        if (CollUtil.isEmpty(qaPairs)) {
            // 如果没有识别到 QA 格式，按段落切分
            return fallbackSplit(text);
        }

        // 处理每个 QA 对
        List<String> result = new ArrayList<>();
        for (QaPair qaPair : qaPairs) {
            result.addAll(splitQaPair(qaPair));
        }
        return result;
    }

    /**
     * 解析 Markdown QA 对
     *
     * @param content 文本内容
     * @return QA 对列表
     */
    private List<QaPair> parseQaPairs(String content) {
        // 找到所有二级标题位置
        List<QaPair> qaPairs = new ArrayList<>();
        List<Integer> headingPositions = new ArrayList<>();
        List<String> questions = new ArrayList<>();
        Matcher matcher = H2_PATTERN.matcher(content);
        while (matcher.find()) {
            headingPositions.add(matcher.start());
            questions.add(matcher.group(1).trim());
        }
        if (CollUtil.isEmpty(headingPositions)) {
            return qaPairs;
        }

        // 首个二级标题之前的前导内容不能丢：作为独立块（question 为 null，按段落切分）
        String preamble = content.substring(0, headingPositions.get(0)).trim();
        if (StrUtil.isNotEmpty(preamble)) {
            qaPairs.add(new QaPair(null, preamble, preamble));
        }

        // 提取每个 QA 对
        for (int i = 0; i < headingPositions.size(); i++) {
            int start = headingPositions.get(i);
            int end = (i + 1 < headingPositions.size())
                    ? headingPositions.get(i + 1)
                    : content.length();
            String qaText = content.substring(start, end).trim();
            String question = questions.get(i);
            // 提取答案部分（去掉问题标题）
            // 文件末尾的标题行可能没有换行符：此时没有答案，不能把标题行当答案
            int newlineIndex = qaText.indexOf('\n');
            String answer = newlineIndex < 0 ? "" : qaText.substring(newlineIndex + 1).trim();
            qaPairs.add(new QaPair(question, answer, qaText));
        }
        return qaPairs;
    }

    /**
     * 切分单个 QA 对
     *
     * @param qaPair QA 对
     * @return 切分后的文本片段列表
     */
    private List<String> splitQaPair(QaPair qaPair) {
        // 如果整个 QA 对不超过限制，保持完整
        List<String> chunks = new ArrayList<>();
        if (qaPair.question == null) {
            return fallbackSplit(qaPair.fullText); // 前导内容
        }
        String fullQa = qaPair.fullText;
        int qaTokens = tokenEstimator.estimate(fullQa);
        if (qaTokens <= chunkSize) {
            chunks.add(fullQa);
            return chunks;
        }

        // 长答案需要切分；问题过长时先截断，保证每个片段（问题 + 正文）不超过上限
        log.debug("[splitQaPair][QA 对 Token 数({}) 超过限制({})，开始智能切分，问题({})]", qaTokens, chunkSize, qaPair.question);
        String question = truncateQuestion(qaPair.question);
        if (StrUtil.isEmpty(qaPair.answer)) {
            // 只有一个超长标题、没有正文：仅保留截断后的标题
            chunks.add("## " + question);
            return chunks;
        }
        List<String> answerChunks = splitLongAnswer(qaPair.answer, question);
        for (String answerChunk : answerChunks) {
            // 每个片段都包含问题
            String chunkText = "## " + question + "\n" + answerChunk;
            chunks.add(chunkText);
        }
        return chunks;
    }

    /**
     * 切分长答案
     *
     * @param answer 答案文本
     * @param question 问题文本
     * @return 切分后的答案片段列表
     */
    private List<String> splitLongAnswer(String answer, String question) {
        List<String> chunks = new ArrayList<>();
        // 预留问题的 Token 空间
        String questionHeader = "## " + question + "\n";
        int questionTokens = tokenEstimator.estimate(questionHeader);
        // 预留 10 个 Token 的缓冲；至少保留 1，避免 <=0 时死循环或每个句子都被判定超限
        int availableTokens = Math.max(1, chunkSize - questionTokens - 10);

        // 先按段落切分
        String[] paragraphs = answer.split(PARAGRAPH_SEPARATOR);
        StringBuilder currentChunk = new StringBuilder();
        int currentTokens = 0;
        for (String paragraph : paragraphs) {
            if (StrUtil.isEmpty(paragraph)) {
                continue;
            }
            int paragraphTokens = tokenEstimator.estimate(paragraph);
            // 如果单个段落就超过限制，需要按句子切分
            if (paragraphTokens > availableTokens) {
                // 先保存当前块
                if (currentChunk.length() > 0) {
                    chunks.add(currentChunk.toString().trim());
                    currentChunk = new StringBuilder();
                    currentTokens = 0;
                }
                // 按句子切分长段落
                chunks.addAll(splitLongParagraph(paragraph, availableTokens));
                continue;
            }
            // 如果加上这个段落会超过限制
            if (currentTokens + paragraphTokens > availableTokens && currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
                currentChunk = new StringBuilder();
                currentTokens = 0;
            }
            if (currentChunk.length() > 0) {
                currentChunk.append("\n\n");
            }
            // 添加段落
            currentChunk.append(paragraph);
            currentTokens += paragraphTokens;
        }

        // 添加最后一块
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }
        return CollUtil.isEmpty(chunks) ? Collections.singletonList(answer) : chunks;
    }

    /**
     * 切分长段落（按句子）
     *
     * @param paragraph 段落文本
     * @param availableTokens 可用的 Token 数
     * @return 切分后的文本片段列表
     */
    private List<String> splitLongParagraph(String paragraph, int availableTokens) {
        // 按句子切分
        List<String> chunks = new ArrayList<>();
        String[] sentences = SENTENCE_PATTERN.split(paragraph);

        // 按句子累积切分
        StringBuilder currentChunk = new StringBuilder();
        int currentTokens = 0;
        for (String sentence : sentences) {
            if (StrUtil.isEmpty(sentence)) {
                continue;
            }
            int sentenceTokens = tokenEstimator.estimate(sentence);
            // 如果单个句子就超过限制，强制切分
            if (sentenceTokens > availableTokens) {
                if (currentChunk.length() > 0) {
                    chunks.add(currentChunk.toString().trim());
                    currentChunk = new StringBuilder();
                    currentTokens = 0;
                }
                chunks.addAll(hardSplit(sentence.trim(), availableTokens));
                continue;
            }
            // 如果加上这个句子会超过限制
            if (currentTokens + sentenceTokens > availableTokens && currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
                currentChunk = new StringBuilder();
                currentTokens = 0;
            }
            // 添加句子
            currentChunk.append(sentence);
            currentTokens += sentenceTokens;
        }

        // 添加最后一块
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }
        return chunks.isEmpty() ? Collections.singletonList(paragraph) : chunks;
    }

    /**
     * 问题（标题）过长时截断，最多占用 chunkSize 的 1/4，保证正文有足够空间
     */
    private String truncateQuestion(String question) {
        int budget = Math.max(1, chunkSize / 4);
        if (tokenEstimator.estimate("## " + question + "\n") <= budget) {
            return question;
        }
        // 二分查找满足预算的最长前缀（至少保留 1 个字符）
        int low = 1;
        int high = question.length();
        while (low < high) {
            int mid = (low + high + 1) >>> 1;
            if (tokenEstimator.estimate("## " + question.substring(0, mid) + "\n") <= budget) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return question.substring(0, low);
    }

    /**
     * 单个句子仍超过上限时按字符窗口强制切分（窗口字符数 = 可用 Token 数，中文 1 字符 ≈ 1 Token，英文只会更小）
     */
    private List<String> hardSplit(String text, int availableTokens) {
        List<String> parts = new ArrayList<>();
        int window = Math.max(1, availableTokens);
        int i = 0;
        while (i < text.length()) {
            int end = Math.min(text.length(), i + window);
            // 避免把代理对（emoji 等）从中间切开
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1)) && end - i > 1) {
                end--;
            }
            parts.add(text.substring(i, end));
            i = end;
        }
        return parts;
    }

    /**
     * 降级切分策略（当未识别到 QA 格式时）
     *
     * @param content 文本内容
     * @return 切分后的文本片段列表
     */
    private List<String> fallbackSplit(String content) {
        // 按段落切分
        List<String> chunks = new ArrayList<>();
        String[] paragraphs = content.split(PARAGRAPH_SEPARATOR);

        // 按段落累积切分
        StringBuilder currentChunk = new StringBuilder();
        int currentTokens = 0;
        for (String paragraph : paragraphs) {
            if (StrUtil.isEmpty(paragraph)) {
                continue;
            }
            int paragraphTokens = tokenEstimator.estimate(paragraph);
            // 如果加上这个段落会超过限制
            if (currentTokens + paragraphTokens > chunkSize && currentChunk.length() > 0) {
                chunks.add(currentChunk.toString().trim());
                currentChunk = new StringBuilder();
                currentTokens = 0;
            }
            // 添加段落
            if (currentChunk.length() > 0) {
                currentChunk.append("\n\n");
            }
            currentChunk.append(paragraph);
            currentTokens += paragraphTokens;
        }

        // 添加最后一块
        if (currentChunk.length() > 0) {
            chunks.add(currentChunk.toString().trim());
        }
        return chunks.isEmpty() ? Collections.singletonList(content) : chunks;
    }

    /**
     * QA 对数据结构
     */
    @AllArgsConstructor
    private static class QaPair {

        /**
         * 问题
         */
        String question;
        /**
         * 答案
         */
        String answer;
        /**
         * 问答的完整文本
         */
        String fullText;

    }

    /**
     * Token 估算器接口
     */
    public interface TokenEstimator {

        int estimate(String text);

    }

    /**
     * 简单的 Token 估算器实现
     * 中文：1 字符 ≈ 1 Token
     * 英文：1 单词 ≈ 1.3 Token
     */
    private static class SimpleTokenEstimator implements TokenEstimator {

        @Override
        public int estimate(String text) {
            if (StrUtil.isEmpty(text)) {
                return 0;
            }

            int chineseChars = 0;
            int englishWords = 0;
            // 简单统计中英文
            for (char c : text.toCharArray()) {
                if (c >= 0x4E00 && c <= 0x9FA5) {
                    chineseChars++;
                }
            }
            // 英文单词估算
            String[] words = text.split("\\s+");
            for (String word : words) {
                if (word.matches(".*[a-zA-Z].*")) {
                    englishWords++;
                }
            }
            return chineseChars + (int) (englishWords * 1.3);
        }
    }

}
