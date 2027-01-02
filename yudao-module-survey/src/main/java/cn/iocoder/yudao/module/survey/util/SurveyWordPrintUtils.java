package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import lombok.AllArgsConstructor;
import lombok.SneakyThrows;
import lombok.experimental.UtilityClass;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFHeaderFooter;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.apache.xmlbeans.XmlCursor;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTText;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 答卷 Word 套打工具类：将 .docx 模板中形如 {{变量名}} 的占位符替换为答卷内容，并生成示例模板
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyWordPrintUtils {

    /**
     * 模板文件的扩展名
     */
    public static final String TEMPLATE_EXTENSION = "docx";
    /**
     * 模板文件的大小上限，单位：字节
     */
    public static final long TEMPLATE_MAX_SIZE = 5 * 1024 * 1024L;

    /**
     * 系统变量
     */
    private static final String VARIABLE_SURVEY_TITLE = "surveyTitle";
    private static final String VARIABLE_ANSWER_ID = "answerId";
    private static final String VARIABLE_USER_NAME = "userName";
    private static final String VARIABLE_DEPT_NAME = "deptName";
    private static final String VARIABLE_SUBMIT_TIME = "submitTime";
    private static final String VARIABLE_DURATION = "duration";
    private static final String VARIABLE_CHANNEL_NAME = "channelName";
    private static final String VARIABLE_TOTAL_SCORE = "totalScore";
    private static final String VARIABLE_LEVEL_NAME = "levelName";
    private static final String VARIABLE_AUDIT_STATUS = "auditStatus";
    private static final String VARIABLE_CHECK_IN_CODE = "checkInCode";
    private static final String VARIABLE_CHECK_IN_TIME = "checkInTime";
    /**
     * 能关联到填写人的系统变量，匿名问卷固定为空串
     */
    private static final Set<String> IDENTITY_VARIABLES = new HashSet<>(Arrays.asList(
            VARIABLE_ANSWER_ID, VARIABLE_USER_NAME, VARIABLE_DEPT_NAME, VARIABLE_CHANNEL_NAME,
            VARIABLE_CHECK_IN_CODE, VARIABLE_CHECK_IN_TIME));

    /**
     * 占位符；变量名的格式同题目 Key
     */
    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{\\{\\s*([a-zA-Z][a-zA-Z0-9_]{0,31})\\s*}}");
    /**
     * 自动生成的题目 Key 的前缀；这类占位符即使题目已不存在，也替换为空串
     */
    private static final String QUESTION_KEY_PREFIX = "q_";
    /**
     * Word 文件不支持的字符：换行、制表以外的控制字符，以及不成对的代理字符
     */
    private static final Pattern INVALID_CHAR_PATTERN = Pattern.compile("[\\p{Cc}\\p{Cs}&&[^\\n\\t]]");

    /**
     * WordprocessingML 的命名空间
     */
    private static final String WORD_NAMESPACE = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final QName TEXT_ELEMENT = new QName(WORD_NAMESPACE, "t");
    private static final QName BREAK_ELEMENT = new QName(WORD_NAMESPACE, "br");
    /**
     * 不影响文字连续性的元素：文字格式，以及 Word 记录的上次分页位置
     */
    private static final Set<QName> IGNORED_ELEMENTS = new HashSet<>(Arrays.asList(
            new QName(WORD_NAMESPACE, "rPr"), new QName(WORD_NAMESPACE, "lastRenderedPageBreak")));
    /**
     * 保留首尾空格的属性
     */
    private static final QName SPACE_ATTRIBUTE = new QName(XMLConstants.XML_NS_URI, "space");
    /**
     * 文字之间的换行、图片等内容在段落文本中的替代字符，避免占位符跨越它们
     */
    private static final char SEPARATOR = '\uFFFC';

    /**
     * 段落中的一段连续文字，对应一个 w:t 元素
     *
     * @author 芋道源码
     */
    @AllArgsConstructor
    private static class TextSegment {

        /**
         * 文字元素
         */
        private final CTText element;
        /**
         * 在段落文本中的开始位置
         */
        private final int start;
        /**
         * 在段落文本中的结束位置，不包含
         */
        private final int end;

    }

    /**
     * 待替换的占位符
     *
     * @author 芋道源码
     */
    @AllArgsConstructor
    private static class Replacement {

        /**
         * 在段落文本中的开始位置
         */
        private final int start;
        /**
         * 在段落文本中的结束位置，不包含
         */
        private final int end;
        /**
         * 替换后的内容
         */
        private final String value;

    }

    // ========== 模板渲染 ==========

    /**
     * 判断内容是否为能够打开的 .docx 文件
     *
     * @param content 文件内容
     * @return 是否有效
     */
    public static boolean isValidTemplate(byte[] content) {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(content))) {
            return document.getDocument().getBody() != null;
        } catch (IOException | RuntimeException ex) {
            // 压缩包损坏、缺少正文，或实际为 Excel 等其它格式
            return false;
        }
    }

    /**
     * 渲染模板：替换正文、表格（含嵌套表格）、页眉与页脚中的占位符，保留占位符所在位置的文字格式
     *
     * @param template 模板内容
     * @param variables 变量，参见 {@link #buildVariables}
     * @return 渲染后的 .docx 文件内容
     */
    @SneakyThrows
    public static byte[] render(byte[] template, Map<String, String> variables) {
        try (XWPFDocument document = new XWPFDocument(new ByteArrayInputStream(template));
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            renderElements(document.getBodyElements(), variables);
            for (XWPFHeaderFooter header : document.getHeaderList()) {
                renderElements(header.getBodyElements(), variables);
            }
            for (XWPFHeaderFooter footer : document.getFooterList()) {
                renderElements(footer.getBodyElements(), variables);
            }
            document.write(output);
            return output.toByteArray();
        }
    }

    /**
     * 渲染段落与表格；单元格内可以再嵌套表格，因此递归处理
     */
    private static void renderElements(List<IBodyElement> elements, Map<String, String> variables) {
        for (IBodyElement element : elements) {
            if (element instanceof XWPFParagraph) {
                renderParagraph((XWPFParagraph) element, variables);
            } else if (element instanceof XWPFTable) {
                for (XWPFTableRow row : ((XWPFTable) element).getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        renderElements(cell.getBodyElements(), variables);
                    }
                }
            }
        }
    }

    /**
     * 渲染一个段落
     *
     * Word 会把一个占位符拆到多个 Run 中，因此按整段文本查找，再把内容写入占位符开始的 Run，并清除其余 Run 中的片段
     */
    private static void renderParagraph(XWPFParagraph paragraph, Map<String, String> variables) {
        // 1. 拼接整段文本，并记录每段文字的位置
        StringBuilder text = new StringBuilder();
        List<TextSegment> segments = new ArrayList<>();
        for (XWPFRun run : paragraph.getRuns()) {
            collectSegments(run, text, segments);
        }

        // 2. 查找占位符；只查找一次，答案中即使包含占位符也不会再次替换
        List<Replacement> replacements = new ArrayList<>();
        Matcher matcher = PLACEHOLDER_PATTERN.matcher(text);
        while (matcher.find()) {
            String name = matcher.group(1);
            String value = variables.get(name);
            if (value == null && !name.startsWith(QUESTION_KEY_PREFIX)) {
                continue;
            }
            replacements.add(new Replacement(matcher.start(), matcher.end(), StrUtil.nullToEmpty(value)));
        }

        // 3. 改写涉及的文字；先全部计算完成，再修改文档
        if (replacements.isEmpty()) {
            return;
        }
        Map<TextSegment, String> segmentTexts = new HashMap<>();
        for (TextSegment segment : segments) {
            String value = replaceSegment(text, segment, replacements);
            if (value != null) {
                segmentTexts.put(segment, value);
            }
        }
        segmentTexts.forEach((segment, value) -> setText(segment.element, value));
    }

    /**
     * 收集一个 Run 中的文字
     */
    private static void collectSegments(XWPFRun run, StringBuilder text, List<TextSegment> segments) {
        try (XmlCursor cursor = run.getCTR().newCursor()) {
            for (boolean exists = cursor.toFirstChild(); exists; exists = cursor.toNextSibling()) {
                if (TEXT_ELEMENT.equals(cursor.getName())) {
                    int start = text.length();
                    CTText element = (CTText) cursor.getObject();
                    text.append(element.getStringValue());
                    segments.add(new TextSegment(element, start, text.length()));
                } else if (!IGNORED_ELEMENTS.contains(cursor.getName())) {
                    text.append(SEPARATOR);
                }
            }
        }
    }

    /**
     * 计算一段文字替换后的内容
     *
     * @return 替换后的内容；不涉及占位符时返回 null
     */
    private static String replaceSegment(CharSequence text, TextSegment segment, List<Replacement> replacements) {
        StringBuilder result = new StringBuilder();
        int position = segment.start;
        boolean changed = false;
        for (Replacement replacement : replacements) {
            if (replacement.end <= segment.start || replacement.start >= segment.end) {
                continue;
            }
            changed = true;
            // 占位符从这段文字开始时写入内容；从前面的文字延续过来时，只去掉占用的部分
            if (replacement.start >= segment.start) {
                result.append(text, position, replacement.start).append(replacement.value);
            }
            position = Math.min(replacement.end, segment.end);
        }
        return changed ? result.append(text, position, segment.end).toString() : null;
    }

    /**
     * 写入文字；换行转为 w:br 元素，与 {@link XWPFRun#addBreak()} 相同，但不改变 Run 内后续内容的顺序
     */
    private static void setText(CTText element, String value) {
        List<String> lines = StrUtil.split(value, '\n');
        element.setStringValue(lines.get(0));
        try (XmlCursor cursor = element.newCursor()) {
            cursor.setAttributeText(SPACE_ATTRIBUTE, "preserve");
            // 移动到该元素之后，依次插入换行与下一行的文字
            cursor.toEndToken();
            cursor.toNextToken();
            for (String line : lines.subList(1, lines.size())) {
                cursor.insertElement(BREAK_ELEMENT);
                cursor.beginElement(TEXT_ELEMENT);
                cursor.insertAttributeWithValue(SPACE_ATTRIBUTE, "preserve");
                cursor.insertChars(line);
                cursor.toNextToken();
            }
        }
    }

    // ========== 变量 ==========

    /**
     * 构建一份答卷的变量；没有值的变量为空串，避免打印出占位符
     *
     * @param survey 问卷
     * @param answer 答卷
     * @param anonymous 答卷是否按匿名处理
     * @param questionKeys 问卷全部版本的题目 Key，包含已删除的题目
     * @param questionMap 答卷所属版本的题目，Key 为题目 Key
     * @return 变量，Key 为变量名
     */
    public static Map<String, String> buildVariables(SurveyDO survey, SurveyAnswerRespVO answer, boolean anonymous,
                                                     Collection<String> questionKeys,
                                                     Map<String, SurveyQuestion> questionMap) {
        // 1. 题目
        Map<String, String> variables = new HashMap<>();
        questionKeys.forEach(key -> variables.put(key, ""));
        Map<String, Object> answers = answer.getAnswers() != null ? answer.getAnswers() : Collections.emptyMap();
        questionMap.forEach((key, question) -> variables.put(key, SurveyAnswerUtils.format(question, answers.get(key))));

        // 2. 系统变量
        variables.put(VARIABLE_SURVEY_TITLE, SurveyAnswerUtils.toSingleLineText(survey.getTitle()));
        variables.put(VARIABLE_ANSWER_ID, String.valueOf(answer.getId()));
        variables.put(VARIABLE_USER_NAME, answer.getUserName());
        variables.put(VARIABLE_DEPT_NAME, answer.getDeptName());
        // 匿名答卷的提交时间只精确到天，不输出无意义的 00:00:00
        variables.put(VARIABLE_SUBMIT_TIME, LocalDateTimeUtil.format(answer.getEndTime(),
                anonymous ? DatePattern.NORM_DATE_PATTERN : DatePattern.NORM_DATETIME_PATTERN));
        variables.put(VARIABLE_DURATION, answer.getDuration() != null ? answer.getDuration() + "秒" : null);
        variables.put(VARIABLE_CHANNEL_NAME, SurveySettingUtils.getChannelNameMap(survey.getChannels())
                .getOrDefault(answer.getChannelCode(), answer.getChannelCode()));
        variables.put(VARIABLE_TOTAL_SCORE, answer.getTotalScore() != null
                ? SurveyValueUtils.formatNumber(answer.getTotalScore()) : null);
        variables.put(VARIABLE_LEVEL_NAME, SurveyAnswerUtils.toSingleLineText(answer.getLevelName()));
        variables.put(VARIABLE_AUDIT_STATUS, getAuditStatusText(answer.getAuditStatus()));
        variables.put(VARIABLE_CHECK_IN_CODE, answer.getCheckInCode());
        variables.put(VARIABLE_CHECK_IN_TIME,
                LocalDateTimeUtil.format(answer.getCheckInTime(), DatePattern.NORM_DATETIME_PATTERN));
        if (anonymous) {
            IDENTITY_VARIABLES.forEach(name -> variables.put(name, ""));
        }

        // 3. 统一换行符，并去掉 Word 不支持的字符
        variables.replaceAll((name, value) -> INVALID_CHAR_PATTERN.matcher(
                StrUtil.nullToEmpty(value).replace("\r\n", "\n").replace('\r', '\n')).replaceAll(""));
        return variables;
    }

    /**
     * 获得审核状态在文档中的文案
     */
    private static String getAuditStatusText(Integer auditStatus) {
        if (SurveyAnswerAuditStatusEnum.APPROVED.getStatus().equals(auditStatus)) {
            return "已通过";
        }
        if (SurveyAnswerAuditStatusEnum.REJECTED.getStatus().equals(auditStatus)) {
            return "已拒绝";
        }
        return SurveyAnswerAuditStatusEnum.PENDING.getStatus().equals(auditStatus)
                ? SurveyAnswerAuditStatusEnum.PENDING.getName() : SurveyAnswerAuditStatusEnum.NONE.getName();
    }

    // ========== 示例模板 ==========

    /**
     * 生成示例模板：问卷标题、基础信息表格与题目表格，可在 Word 中调整排版后上传
     *
     * @param schema 问卷内容
     * @param anonymous 是否匿名问卷，匿名时不包含能关联到填写人的变量
     * @return .docx 文件内容
     */
    @SneakyThrows
    public static byte[] buildSampleTemplate(SurveySchema schema, boolean anonymous) {
        try (XWPFDocument document = new XWPFDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            // 1. 页面与标题
            SurveyReportExportUtils.initDocument(document);
            XWPFParagraph title = document.createParagraph();
            title.setAlignment(ParagraphAlignment.CENTER);
            title.setSpacingAfter(200);
            SurveyReportExportUtils.addRun(title, toPlaceholder(VARIABLE_SURVEY_TITLE), 22, true);

            // 2. 基础信息
            List<List<String>> infoRows = new ArrayList<>();
            addInfoRow(infoRows, "答卷编号", VARIABLE_ANSWER_ID, anonymous);
            addInfoRow(infoRows, "提交人", VARIABLE_USER_NAME, anonymous);
            addInfoRow(infoRows, "部门", VARIABLE_DEPT_NAME, anonymous);
            addInfoRow(infoRows, "提交时间", VARIABLE_SUBMIT_TIME, anonymous);
            addInfoRow(infoRows, "作答用时", VARIABLE_DURATION, anonymous);
            addInfoRow(infoRows, "投放渠道", VARIABLE_CHANNEL_NAME, anonymous);
            addInfoRow(infoRows, "测评总分", VARIABLE_TOTAL_SCORE, anonymous);
            addInfoRow(infoRows, "测评等级", VARIABLE_LEVEL_NAME, anonymous);
            addInfoRow(infoRows, "审核状态", VARIABLE_AUDIT_STATUS, anonymous);
            addInfoRow(infoRows, "核销码", VARIABLE_CHECK_IN_CODE, anonymous);
            addInfoRow(infoRows, "核销时间", VARIABLE_CHECK_IN_TIME, anonymous);
            SurveyReportExportUtils.addSectionTitle(document, "一、基础信息");
            SurveyReportExportUtils.addTable(document, Arrays.asList("项目", "内容"), infoRows);

            // 3. 题目
            List<List<String>> questionRows = new ArrayList<>();
            for (SurveyQuestion question : SurveySchemaUtils.getAnswerableQuestions(schema)) {
                questionRows.add(Arrays.asList((questionRows.size() + 1) + ". "
                        + SurveyAnswerUtils.toSingleLineText(question.getTitle()), toPlaceholder(question.getKey())));
            }
            SurveyReportExportUtils.addSectionTitle(document, "二、答卷内容");
            SurveyReportExportUtils.addTable(document, Arrays.asList("题目", "答案"), questionRows);

            // 4. 输出
            document.write(output);
            return output.toByteArray();
        }
    }

    /**
     * 添加一行基础信息；匿名问卷跳过能关联到填写人的变量
     */
    private static void addInfoRow(List<List<String>> rows, String name, String variable, boolean anonymous) {
        if (!anonymous || !IDENTITY_VARIABLES.contains(variable)) {
            rows.add(Arrays.asList(name, toPlaceholder(variable)));
        }
    }

    private static String toPlaceholder(String variable) {
        return "{{" + variable + "}}";
    }

}
