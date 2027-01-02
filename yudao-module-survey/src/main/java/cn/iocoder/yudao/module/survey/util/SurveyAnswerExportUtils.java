package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerAuditStatusEnum;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationConfig;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyEvaluationItem;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreEngine;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.io.IOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;

/**
 * 答卷导出工具类：构建 Excel、CSV 的动态列与附件清单
 *
 * @author 芋道源码
 */
@UtilityClass
@Slf4j
public class SurveyAnswerExportUtils {

    /**
     * 固定列的 Key，供自定义导出列使用
     */
    public static final String COLUMN_ID = "$id";
    public static final String COLUMN_VERSION = "$version";
    public static final String COLUMN_STATUS = "$status";
    public static final String COLUMN_AUDIT_STATUS = "$auditStatus";
    public static final String COLUMN_CHANNEL = "$channel";
    public static final String COLUMN_USER = "$user";
    public static final String COLUMN_DEPT = "$dept";
    public static final String COLUMN_START_TIME = "$startTime";
    public static final String COLUMN_END_TIME = "$endTime";
    public static final String COLUMN_DURATION = "$duration";
    public static final String COLUMN_SWITCH_SCREEN_COUNT = "$switchScreenCount";
    public static final String COLUMN_USER_IP = "$userIp";
    public static final String COLUMN_IP_REGION = "$ipRegion";
    public static final String COLUMN_USER_AGENT = "$userAgent";
    public static final String COLUMN_OS = "$os";
    public static final String COLUMN_BROWSER = "$browser";
    public static final String COLUMN_EXT_VALUE = "$extValue";
    public static final String COLUMN_TOTAL_SCORE = "$totalScore";
    public static final String COLUMN_LEVEL_NAME = "$levelName";
    public static final String COLUMN_CHECK_IN_CODE = "$checkInCode";
    public static final String COLUMN_CHECK_IN_TIME = "$checkInTime";
    public static final String COLUMN_REVIEW_REMARK = "$reviewRemark";
    /**
     * 微信 OpenID 列的 Key；属于敏感信息，只有指定导出时才输出
     */
    public static final String COLUMN_WECHAT_OPENID = "wechatOpenid";
    /**
     * 微信 OpenID 列的表头
     */
    public static final String COLUMN_WECHAT_OPENID_TITLE = "微信 OpenID";

    /**
     * 已删除的题目、选项、行列在表头中的标记
     */
    static final String REMOVED_SUFFIX = "（已删除）";
    /**
     * 题目拆列后的第二级表头，导入时据此识别
     */
    static final String SUB_HEAD_START = "开始";
    static final String SUB_HEAD_END = "结束";
    static final String SUB_HEAD_SCORE = "分值";
    static final String SUB_HEAD_REASON = "补充说明";
    static final String SUB_HEAD_UNMATCHED = "未匹配的选项";
    static final String SUB_HEAD_OTHER_TEXT = "补充文本";

    /**
     * 记录下载失败附件的文件名
     */
    public static final String ATTACHMENT_FAILED_FILENAME = "未能导出的附件.txt";
    /**
     * 压缩包内文件名的最大长度；原始文件名来自答卷，过长时会导致整个压缩包写入失败
     */
    private static final int ATTACHMENT_NAME_MAX_LENGTH = 100;
    /**
     * 按模板命名时，全部目录的最大总长度；加上文件名后，解压路径不超出 Windows 的 260 个字符
     */
    private static final int ATTACHMENT_FOLDER_MAX_LENGTH = 120;
    /**
     * 按模板命名时，单级目录、题目标题与提交人的最大长度
     */
    private static final int ATTACHMENT_SEGMENT_MAX_LENGTH = 50;
    /**
     * 扩展名的最大长度
     */
    private static final int ATTACHMENT_EXTENSION_MAX_LENGTH = 20;
    /**
     * 附件命名模板的变量
     */
    private static final Pattern ATTACHMENT_VARIABLE_PATTERN =
            Pattern.compile("\\{(serialNo|questionTitle|userName|submitDate|sourceName)}");

    /**
     * 固定列
     *
     * @author 芋道源码
     */
    @Getter
    @AllArgsConstructor
    public static class BaseColumn {

        /**
         * 列 Key
         */
        private final String key;
        /**
         * 表头
         */
        private final String title;
        /**
         * 取值函数：入参为答卷，返回单元格的值
         */
        private final Function<SurveyAnswerRespVO, Object> valueFunction;

    }

    /**
     * 题目列的取值函数
     *
     * @author 芋道源码
     */
    @FunctionalInterface
    public interface QuestionValueFunction {

        /**
         * 获得单元格的值
         *
         * @param question 答卷所属版本的题目
         * @param scores 答卷所属版本的选项分值，Key 为选项或矩阵列 Key；不按分值导出时为空
         * @param answer 该题答案
         * @return String 或 BigDecimal
         */
        Object apply(SurveyQuestion question, Map<String, BigDecimal> scores, Object answer);

    }

    /**
     * 题目列
     *
     * @author 芋道源码
     */
    @Getter
    @AllArgsConstructor
    public static class QuestionColumn {

        /**
         * 题目 Key
         */
        private final String questionKey;
        /**
         * 多级表头
         */
        private final List<String> heads;
        /**
         * 取值函数
         */
        private final QuestionValueFunction valueFunction;

    }

    /**
     * 答卷导出的动态列：跨版本合并后的题目按题型拆成一列或多列
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor
    private static class QuestionColumnBuilder {

        /**
         * 跨版本合并后的题目
         */
        private final Collection<SurveyMergedQuestionRespBO> questions;
        /**
         * 多选题是否按选项展开为 0、1 列
         */
        private final boolean expandMultiple;
        /**
         * 要导出的列 Key，为空时导出全部
         */
        private final Collection<String> columnKeys;

        /**
         * 已构建的题目列，按题目顺序排列
         */
        private final List<QuestionColumn> columns = new ArrayList<>();
        /**
         * 当前题目的表头
         */
        private String title;
        /**
         * 当前题目已使用的二级表头
         */
        private final Set<String> subTitles = new HashSet<>();

        /**
         * 构建全部题目的列
         */
        List<QuestionColumn> build() {
            int no = 1;
            for (SurveyMergedQuestionRespBO merged : questions) {
                // 题号避免标题相同的题目被合并表头；已删除的题目不再占用题号，改带 Key 区分
                String text = SurveyAnswerUtils.toSingleLineText(merged.getQuestion().getTitle());
                title = merged.getRemoved() ? text + REMOVED_SUFFIX + merged.getQuestion().getKey() : no++ + ". " + text;
                // 跳过不导出的题目；放在计算题号之后，保持与问卷题号一致
                if (!isColumnSelected(columnKeys, merged.getQuestion().getKey())) {
                    continue;
                }
                subTitles.clear();
                addQuestion(merged);
            }
            return columns;
        }

        /**
         * 按题型添加一道题的列
         */
        private void addQuestion(SurveyMergedQuestionRespBO merged) {
            SurveyQuestion question = merged.getQuestion();
            switch (SurveyQuestionTypeEnum.of(question.getType())) { // 合并后的题目均为已知题型
                case RADIO:
                case IMAGE_RADIO:
                case BOOLEAN:
                case SELECT_RADIO:
                    addSingle(question, QuestionColumnBuilder::getChoiceValue);
                    break;
                case CHECKBOX:
                case IMAGE_CHECKBOX:
                case SELECT_CHECKBOX:
                    if (expandMultiple) {
                        addMultipleChoice(merged);
                    } else {
                        addSingle(question, QuestionColumnBuilder::getChoiceValue);
                    }
                    break;
                case IMAGE_HOTSPOT:
                    if (expandMultiple && SurveyValueUtils.isMultiChoice(question)) {
                        addMultipleChoice(merged);
                    } else {
                        addSingle(question, QuestionColumnBuilder::getChoiceValue);
                    }
                    break;
                case RATE:
                case SCALE:
                case NPS:
                case SLIDER:
                case INPUT_NUMBER:
                case FORMULA:
                    addNumber(merged);
                    break;
                case DATE_RANGE:
                    add(question, SUB_HEAD_START, (current, scores, answer) -> SurveyValueUtils.toText(SurveyValueUtils.asMap(answer).get("start")));
                    add(question, SUB_HEAD_END, (current, scores, answer) -> SurveyValueUtils.toText(SurveyValueUtils.asMap(answer).get("end")));
                    break;
                case PROPORTION:
                    for (SurveyOption option : SurveyAnswerUtils.getOptions(question)) {
                        add(question, getSubTitle(option.getLabel(), merged.getRemovedOptionKeys().contains(option.getKey())),
                                (current, scores, answer) -> toNumber(SurveyValueUtils.asMap(answer).get(option.getKey())));
                    }
                    break;
                case MULTI_BLANK:
                case HORZ_BLANK:
                    for (SurveyAxis blank : CollUtil.emptyIfNull(question.getBlanks())) {
                        add(question, getSubTitle(blank.getLabel(), merged.getRemovedColumnKeys().contains(blank.getKey())),
                                (current, scores, answer) -> getCellValue(current, blank,
                                        SurveyValueUtils.asMap(answer).get(blank.getKey())));
                    }
                    break;
                case MATRIX_RADIO:
                case MATRIX_CHECKBOX:
                    addMatrixRows(merged, QuestionColumnBuilder::getMatrixChoiceValue);
                    break;
                case MATRIX_SCALE:
                case MATRIX_RATE:
                case MATRIX_SLIDER:
                    addMatrixRows(merged, (current, scores, value) -> toNumber(value));
                    break;
                case MATRIX_INPUT:
                case MATRIX_NUMBER:
                case MATRIX_SELECT:
                case MATRIX_MIXED:
                    addMatrixCells(merged);
                    break;
                default:
                    addSingle(question, (current, scores, answer) -> SurveyAnswerUtils.format(current, answer));
            }
        }

        /**
         * 数值题一列；评分、NPS 的任一版本开启追问时，拆成分值与补充说明两列
         */
        private void addNumber(SurveyMergedQuestionRespBO merged) {
            SurveyQuestion question = merged.getQuestion();
            QuestionValueFunction scoreFunction = (current, scores, answer) ->
                    toNumber(answer instanceof Map ? SurveyValueUtils.getScoreValue(answer) : answer);
            if (!Boolean.TRUE.equals(merged.getHistoryScoreInput()) && !SurveyValueUtils.hasScoreInput(question)) {
                addSingle(question, scoreFunction);
                return;
            }
            add(question, SUB_HEAD_SCORE, scoreFunction);
            add(question, SUB_HEAD_REASON, (current, scores, answer) -> StrUtil.nullToEmpty(SurveyValueUtils.getScoreReason(answer)));
        }

        /**
         * 多选按选项展开：选中为分值，没有分值时为 1，未选为 0，没作答留空；「其他」的补充文本单独一列
         */
        private void addMultipleChoice(SurveyMergedQuestionRespBO merged) {
            SurveyQuestion question = merged.getQuestion();
            List<SurveyOption> options = SurveyAnswerUtils.getOptions(question);
            for (SurveyOption option : options) {
                add(question, getSubTitle(option.getLabel(), merged.getRemovedOptionKeys().contains(option.getKey())),
                        (current, scores, answer) -> answer == null ? null
                                : SurveyAnswerUtils.getChoiceKeys(answer).contains(option.getKey())
                                ? scores.getOrDefault(option.getKey(), BigDecimal.ONE) : BigDecimal.ZERO);
            }
            if (Boolean.TRUE.equals(merged.getDynamicOption())) {
                // 动态选项被删除后没有对应的列，输出提交时的文案；没有文案快照时输出 Key，避免丢失答案
                Set<String> optionKeys = convertSet(options, SurveyOption::getKey);
                add(question, SUB_HEAD_UNMATCHED, (current, scores, answer) -> StrUtil.join("，",
                        convertList(SurveyAnswerUtils.getChoiceKeys(answer),
                                key -> SurveyAnswerUtils.getChoiceLabel(options, answer, key), key -> !optionKeys.contains(key))));
            }
            if (Boolean.TRUE.equals(merged.getHistoryOther())
                    || CollUtil.contains(options, option -> Boolean.TRUE.equals(option.getOther()))) {
                add(question, SUB_HEAD_OTHER_TEXT, (current, scores, answer) -> StrUtil.join("，", convertList(
                        SurveyValueUtils.asMap(SurveyValueUtils.asMap(answer).get("texts")).values(), SurveyValueUtils::toText)));
            }
        }

        /**
         * 矩阵每行一列
         */
        private void addMatrixRows(SurveyMergedQuestionRespBO merged, QuestionValueFunction function) {
            for (SurveyAxis row : CollUtil.emptyIfNull(merged.getQuestion().getRows())) {
                add(merged.getQuestion(), getSubTitle(row.getLabel(), merged.getRemovedRowKeys().contains(row.getKey())),
                        (current, scores, answer) -> function.apply(current, scores,
                                SurveyValueUtils.asMap(answer).get(row.getKey())));
            }
        }

        /**
         * 矩阵每个单元格一列
         */
        private void addMatrixCells(SurveyMergedQuestionRespBO merged) {
            SurveyQuestion question = merged.getQuestion();
            for (SurveyAxis row : CollUtil.emptyIfNull(question.getRows())) {
                for (SurveyAxis col : CollUtil.emptyIfNull(question.getCols())) {
                    boolean removed = merged.getRemovedRowKeys().contains(row.getKey())
                            || merged.getRemovedColumnKeys().contains(col.getKey());
                    String label = SurveyAnswerUtils.toSingleLineText(row.getLabel()) + " - "
                            + SurveyAnswerUtils.toSingleLineText(col.getLabel());
                    add(question, getSubTitle(label, removed), (current, scores, answer) ->
                            getCellValue(current, col, SurveyValueUtils.asMap(
                                    SurveyValueUtils.asMap(answer).get(row.getKey())).get(col.getKey())));
                }
            }
        }

        /**
         * 整题一列，两级表头相同
         */
        private void addSingle(SurveyQuestion question, QuestionValueFunction function) {
            columns.add(new QuestionColumn(question.getKey(), Arrays.asList(title, title), function));
        }

        /**
         * 添加带二级表头的列
         */
        private void add(SurveyQuestion question, String subTitle, QuestionValueFunction function) {
            // 同题内二级表头重名时，表格会把相邻的合并成一格
            String uniqueTitle = subTitle;
            for (int i = 2; !subTitles.add(uniqueTitle); i++) {
                uniqueTitle = subTitle + "（" + i + "）";
            }
            columns.add(new QuestionColumn(question.getKey(), Arrays.asList(title, uniqueTitle), function));
        }

        /**
         * 获得二级表头，已删除的选项、行列带标记
         */
        private static String getSubTitle(String label, boolean removed) {
            return SurveyAnswerUtils.toSingleLineText(label) + (removed ? REMOVED_SUFFIX : "");
        }

        /**
         * 选择题的值：没有分值时为选项文案
         */
        private static Object getChoiceValue(SurveyQuestion question, Map<String, BigDecimal> scores, Object answer) {
            return CollUtil.isEmpty(scores) ? SurveyAnswerUtils.format(question, answer)
                    : getScoreOrLabel(SurveyAnswerUtils.getOptions(question), scores, answer);
        }

        /**
         * 矩阵单选、多选的一行：列当作选项翻译
         */
        private static Object getMatrixChoiceValue(SurveyQuestion question, Map<String, BigDecimal> scores, Object value) {
            return getScoreOrLabel(SurveyAnswerUtils.getColAsOptions(question), scores, value);
        }

        /**
         * 选中项优先输出分值，没有分值时输出文案；只选中一项且有分值时输出数值，便于统计
         */
        private static Object getScoreOrLabel(List<SurveyOption> options, Map<String, BigDecimal> scores, Object answer) {
            List<String> keys = SurveyAnswerUtils.getChoiceKeys(answer);
            if (keys.size() == 1 && scores.get(keys.get(0)) != null) {
                return scores.get(keys.get(0));
            }
            return StrUtil.join("，", convertList(keys, key -> scores.get(key) != null
                    ? SurveyValueUtils.formatNumber(scores.get(key))
                    : SurveyAnswerUtils.formatChoiceKey(options, answer, key)));
        }

        /**
         * 单元格、填空项的值：数字列输出数值
         */
        private static Object getCellValue(SurveyQuestion question, SurveyAxis axis, Object value) {
            return SurveyValueUtils.getCellType(question, axis) == SurveyCellTypeEnum.NUMBER ? toNumber(value)
                    : SurveyAnswerUtils.formatCell(question, axis.getKey(), value);
        }

        /**
         * 转为数值；形态不符时原样输出文本
         */
        private static Object toNumber(Object value) {
            BigDecimal number = SurveyValueUtils.toDecimal(value);
            return number != null ? number : SurveyValueUtils.toText(value);
        }

    }

    /**
     * 待打包的附件
     *
     * @author 芋道源码
     */
    @Getter
    @AllArgsConstructor
    public static class Attachment {

        /**
         * 附件地址，不带查询串
         */
        private final String url;
        /**
         * 压缩包内的路径
         */
        private final String entryName;
        /**
         * 文件大小，单位：字节；取自答案，手写签名没有时为 0
         */
        private final long size;

    }

    /**
     * 附件收集器：逐份收集答卷的附件，并生成压缩包内不重复的路径
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor
    public static class AttachmentCollector {

        /**
         * 问卷编号
         */
        private final Long surveyId;
        /**
         * 附件类题目的名称，参见 {@link #getAttachmentQuestionNameMap(Collection)}
         */
        private final Map<String, String> questionNames;
        /**
         * 答卷是否按匿名处理
         */
        private final boolean anonymous;
        /**
         * 附件命名模板，为空时使用默认命名
         */
        private final String nameTemplate;

        /**
         * 已收集的附件
         */
        @Getter
        private final List<Attachment> attachments = new ArrayList<>();
        /**
         * 压缩包内已使用的路径；失败清单的文件名预先占用
         */
        private final Set<String> entryNames = new HashSet<>(Collections.singleton(ATTACHMENT_FAILED_FILENAME));
        /**
         * 当前答卷的导出序号，从 1 开始
         */
        private int no = 0;

        /**
         * 收集一份答卷的附件
         *
         * @param answer 答卷
         * @param questionMap 答卷所属版本的题目，Key 为题目 Key
         */
        public void collect(SurveyAnswerRespVO answer, Map<String, SurveyQuestion> questionMap) {
            no++;
            questionNames.forEach((questionKey, questionName) ->
                    addAttachments(answer, questionMap.get(questionKey), questionName));
        }

        /**
         * 收集一道题的附件
         */
        private void addAttachments(SurveyAnswerRespVO answer, SurveyQuestion question, String questionName) {
            Object value = isAttachmentQuestion(question) ? answer.getAnswers().get(question.getKey()) : null;
            if (value == null) {
                return;
            }
            List<Object> files = SurveyQuestionTypeEnum.UPLOAD.getType().equals(question.getType()) ? SurveyValueUtils.asList(value)
                    : Collections.singletonList(Collections.singletonMap("url", value));
            for (int i = 0; i < files.size(); i++) {
                Map<String, Object> item = SurveyValueUtils.asMap(files.get(i));
                // 文件记录按不带查询串的地址登记
                String url = StrUtil.subBefore(StrUtil.subBefore(
                        SurveyValueUtils.toText(item.get("url")), "?", false), "#", false);
                if (!HttpUtils.isHttpUrl(url)) {
                    log.warn("[addAttachments][surveyId({}) questionKey({}) 附件地址不正确，已忽略]",
                            surveyId, question.getKey());
                    continue;
                }
                // 原始文件名可能含姓名，匿名时不使用；只取文件名部分，避免解压时越出目录
                String originalName = anonymous ? ""
                        : FileUtil.cleanInvalid(FileUtil.getName(SurveyValueUtils.toText(item.get("name"))));
                BigDecimal size = SurveyValueUtils.toDecimal(item.get("size"));
                attachments.add(new Attachment(url, resolveAttachmentEntryName(
                        answer, question, questionName, originalName, FileUtil.extName(url), i + 1),
                        size != null ? size.longValue() : 0));
            }
        }

        /**
         * 获得附件在压缩包内的路径
         *
         * @param answer 答卷
         * @param question 答卷所属版本的题目
         * @param questionName 题目名称，如「第 1 题」
         * @param originalName 原始文件名，匿名时为空
         * @param urlExtension 附件地址的扩展名
         * @param index 附件在该题内的序号，从 1 开始
         * @return 路径，不与已有的重复
         */
        private String resolveAttachmentEntryName(SurveyAnswerRespVO answer, SurveyQuestion question, String questionName,
                                                  String originalName, String urlExtension, int index) {
            // 匿名时用导出序号，不输出答卷编号
            String serialNo = String.valueOf(anonymous ? no : answer.getId());
            // 情况一：默认命名；文件名过长时保留末尾，扩展名不丢
            if (StrUtil.isBlank(nameTemplate)) {
                String prefix = "答卷" + serialNo + "/" + questionName + "_";
                String name = StrUtil.blankToDefault(StrUtil.subSufByLength(originalName, ATTACHMENT_NAME_MAX_LENGTH),
                        index + (StrUtil.isNotEmpty(urlExtension) ? "." + urlExtension : ""));
                String entryName = prefix + name;
                for (int i = 2; !entryNames.add(entryName); i++) {
                    entryName = prefix + i + "_" + name;
                }
                return entryName;
            }

            // 情况二：按模板命名
            // 1. 替换变量；变量值已去除路径分隔符，不会产生新的目录
            Map<String, String> variables = new HashMap<>();
            variables.put("serialNo", serialNo);
            variables.put("questionTitle", StrUtil.blankToDefault(cleanPathSegment(
                    SurveyAnswerUtils.toSingleLineText(question.getTitle()), ATTACHMENT_SEGMENT_MAX_LENGTH), questionName));
            variables.put("userName", anonymous ? "" : cleanPathSegment(answer.getUserName(), ATTACHMENT_SEGMENT_MAX_LENGTH));
            variables.put("submitDate", LocalDateTimeUtil.format(answer.getEndTime(), DatePattern.PURE_DATE_PATTERN));
            variables.put("sourceName", StrUtil.blankToDefault(cleanPathSegment(
                    FileUtil.mainName(originalName), ATTACHMENT_NAME_MAX_LENGTH), String.valueOf(index)));
            String path = ReUtil.replaceAll(nameTemplate, ATTACHMENT_VARIABLE_PATTERN,
                    matcher -> Matcher.quoteReplacement(variables.get(matcher.group(1))));
            // 2. 拼接目录；清洗后为空的层级（含 .、..）忽略，超出总长度的层级不再保留
            List<String> segments = StrUtil.split(path.replace('\\', '/'), '/');
            StringBuilder folder = new StringBuilder();
            for (String segment : segments.subList(0, segments.size() - 1)) {
                String name = cleanPathSegment(segment, ATTACHMENT_SEGMENT_MAX_LENGTH);
                if (folder.length() + name.length() >= ATTACHMENT_FOLDER_MAX_LENGTH) {
                    break;
                }
                if (StrUtil.isNotEmpty(name)) {
                    folder.append(name).append('/');
                }
            }
            // 3. 拼接文件名；没有以原扩展名结尾时补上，重名时追加序号
            String extension = cleanPathSegment(StrUtil.blankToDefault(FileUtil.extName(originalName), urlExtension),
                    ATTACHMENT_EXTENSION_MAX_LENGTH);
            String suffix = StrUtil.isNotEmpty(extension) ? "." + extension : "";
            String name = StrUtil.blankToDefault(cleanPathSegment(StrUtil.removeSuffixIgnoreCase(
                            StrUtil.trim(segments.get(segments.size() - 1)), suffix),
                    ATTACHMENT_NAME_MAX_LENGTH - suffix.length()), String.valueOf(index));
            String entryName = folder + name + suffix;
            for (int i = 2; !entryNames.add(entryName); i++) {
                entryName = folder + name + "_" + i + suffix;
            }
            return entryName;
        }

        /**
         * 清洗一级路径：去除非法字符、控制字符与截断产生的半个字符，以及首尾空白、末尾的点；因此 .、.. 返回空串
         */
        private static String cleanPathSegment(String text, int maxLength) {
            String name = StrUtil.nullToEmpty(FileUtil.cleanInvalid(text)).replaceAll("\\p{Cc}", "");
            return StrUtil.subPre(name, maxLength).replaceAll("\\p{Cs}", "").replaceAll("^\\s+|[\\s.]+$", "");
        }

    }

    // ==================== 答卷 Excel、CSV ====================

    /**
     * 构建固定列；匿名问卷不输出答卷编号、渠道、提交人、部门、开始时间、IP 与归属地、浏览器标识与系统信息、外部参数、核销码与核销时间
     *
     * 审核状态、切屏次数、核销码与核销时间，在问卷开启对应设置，或指定了该列时输出
     *
     * @param survey 问卷
     * @param anonymous 答卷是否按匿名处理
     * @param evaluation 是否存在开启测评的版本
     * @param columnKeys 要导出的列 Key，为空时导出全部；匿名问卷不输出的列，指定了也不输出；
     *                   微信 OpenID 必须指定才输出
     * @return 固定列列表
     */
    public static List<BaseColumn> buildBaseColumns(SurveyDO survey, boolean anonymous, boolean evaluation,
                                                    Collection<String> columnKeys) {
        Map<String, String> channelNames = SurveySettingUtils.getChannelNameMap(survey.getChannels());
        List<BaseColumn> columns = new ArrayList<>();
        if (!anonymous) {
            // 编号输出为文本，避免超出 Excel 数值精度
            columns.add(new BaseColumn(COLUMN_ID, "答卷编号", answer -> String.valueOf(answer.getId())));
        }
        columns.add(new BaseColumn(COLUMN_VERSION, "问卷版本", answer -> toDecimal(answer.getVersion())));
        columns.add(new BaseColumn(COLUMN_STATUS, "状态", answer -> getStatusName(answer.getStatus())));
        if (SurveySettingUtils.isAuditEnabled(survey) || CollUtil.contains(columnKeys, COLUMN_AUDIT_STATUS)) {
            columns.add(new BaseColumn(COLUMN_AUDIT_STATUS, "审核状态", answer -> getAuditStatusName(answer.getAuditStatus())));
        }
        if (!anonymous) {
            columns.add(new BaseColumn(COLUMN_CHANNEL, "渠道", answer ->
                    channelNames.getOrDefault(answer.getChannelCode(), answer.getChannelCode())));
            columns.add(new BaseColumn(COLUMN_USER, "提交人", SurveyAnswerRespVO::getUserName));
            if (CollUtil.contains(columnKeys, COLUMN_WECHAT_OPENID)) {
                columns.add(new BaseColumn(COLUMN_WECHAT_OPENID, COLUMN_WECHAT_OPENID_TITLE, SurveyAnswerRespVO::getWechatOpenid));
            }
            columns.add(new BaseColumn(COLUMN_DEPT, "部门", SurveyAnswerRespVO::getDeptName));
            columns.add(new BaseColumn(COLUMN_START_TIME, "开始时间", answer ->
                    LocalDateTimeUtil.format(answer.getStartTime(), DatePattern.NORM_DATETIME_PATTERN)));
        }
        columns.add(new BaseColumn(COLUMN_END_TIME, "提交时间", answer -> LocalDateTimeUtil.format(answer.getEndTime(),
                anonymous ? DatePattern.NORM_DATE_PATTERN : DatePattern.NORM_DATETIME_PATTERN)));
        columns.add(new BaseColumn(COLUMN_DURATION, "用时（秒）", answer -> toDecimal(answer.getDuration())));
        if (SurveySettingUtils.isSwitchScreenMonitorEnabled(survey) || CollUtil.contains(columnKeys, COLUMN_SWITCH_SCREEN_COUNT)) {
            columns.add(new BaseColumn(COLUMN_SWITCH_SCREEN_COUNT, "切屏次数", answer -> toDecimal(answer.getSwitchScreenCount())));
        }
        if (!anonymous) {
            columns.add(new BaseColumn(COLUMN_USER_IP, "IP", SurveyAnswerRespVO::getUserIp));
            columns.add(new BaseColumn(COLUMN_IP_REGION, "IP 归属地", SurveyAnswerRespVO::getIpRegion));
            columns.add(new BaseColumn(COLUMN_USER_AGENT, "浏览器标识", SurveyAnswerRespVO::getUserAgent));
            columns.add(new BaseColumn(COLUMN_OS, "操作系统", SurveyAnswerRespVO::getOs));
            columns.add(new BaseColumn(COLUMN_BROWSER, "浏览器", SurveyAnswerRespVO::getBrowser));
            columns.add(new BaseColumn(COLUMN_EXT_VALUE, "外部参数", SurveyAnswerRespVO::getExtValue));
        }
        if (evaluation) {
            columns.add(new BaseColumn(COLUMN_TOTAL_SCORE, "测评总分", SurveyAnswerRespVO::getTotalScore));
            columns.add(new BaseColumn(COLUMN_LEVEL_NAME, "测评等级", SurveyAnswerRespVO::getLevelName));
        }
        boolean checkInEnabled = SurveySettingUtils.isCheckInEnabled(survey);
        if (!anonymous && (checkInEnabled || CollUtil.contains(columnKeys, COLUMN_CHECK_IN_CODE))) {
            columns.add(new BaseColumn(COLUMN_CHECK_IN_CODE, "核销码", SurveyAnswerRespVO::getCheckInCode));
        }
        if (!anonymous && (checkInEnabled || CollUtil.contains(columnKeys, COLUMN_CHECK_IN_TIME))) {
            columns.add(new BaseColumn(COLUMN_CHECK_IN_TIME, "核销时间", answer ->
                    LocalDateTimeUtil.format(answer.getCheckInTime(), DatePattern.NORM_DATETIME_PATTERN)));
        }
        columns.add(new BaseColumn(COLUMN_REVIEW_REMARK, "审核备注", SurveyAnswerRespVO::getReviewRemark));
        return filterList(columns, column -> isColumnSelected(columnKeys, column.key));
    }

    /**
     * 获得全部固定列的表头，用于导入时识别导出的文件
     */
    static Set<String> getBaseColumnTitles() {
        SurveyDO survey = new SurveyDO().setCollect(new SurveyDO.Collect()
                .setAuditEnabled(true).setCheckInEnabled(true).setSwitchScreenMonitorEnabled(true));
        Set<String> titles = convertSet(buildBaseColumns(survey, false, true, null), BaseColumn::getTitle);
        titles.add(COLUMN_WECHAT_OPENID_TITLE);
        return titles;
    }

    /**
     * 去掉导出时为防止公式注入添加的单引号，参见 {@link ExcelUtils#toSafeText(String)}
     */
    static String removeSafePrefix(String text) {
        return text.startsWith("'") && ExcelUtils.toSafeText(text.substring(1)).equals(text) ? text.substring(1) : text;
    }

    /**
     * 判断列是否导出；没有指定导出列时导出全部
     */
    static boolean isColumnSelected(Collection<String> columnKeys, String key) {
        return CollUtil.isEmpty(columnKeys) || columnKeys.contains(key);
    }

    /**
     * 转换为 BigDecimal，空值返回空
     */
    private static BigDecimal toDecimal(Integer value) {
        return value != null ? BigDecimal.valueOf(value) : null;
    }

    /**
     * 获得答卷状态名称，未知状态返回原值
     */
    private static String getStatusName(Integer status) {
        SurveyAnswerStatusEnum statusEnum = ArrayUtil.firstMatch(
                item -> item.getStatus().equals(status), SurveyAnswerStatusEnum.values());
        return statusEnum != null ? statusEnum.getName() : String.valueOf(status);
    }

    /**
     * 获得答卷审核状态名称，未知状态返回原值
     */
    private static String getAuditStatusName(Integer auditStatus) {
        SurveyAnswerAuditStatusEnum statusEnum = ArrayUtil.firstMatch(
                item -> item.getStatus().equals(auditStatus), SurveyAnswerAuditStatusEnum.values());
        return statusEnum != null ? statusEnum.getName() : String.valueOf(auditStatus);
    }

    /**
     * 构建题目列，按题型拆成一列或多列
     *
     * @param questions 跨版本合并后的题目
     * @param expandMultiple 多选题是否按选项展开为 0、1 列
     * @param columnKeys 要导出的题目 Key，为空时导出全部
     * @return 题目列列表
     */
    public static List<QuestionColumn> buildQuestionColumns(Collection<SurveyMergedQuestionRespBO> questions,
                                                            boolean expandMultiple, Collection<String> columnKeys) {
        return new QuestionColumnBuilder(questions, expandMultiple, columnKeys).build();
    }

    /**
     * 获得问卷内容里各题的选项分值；分值只在测评配置中维护，没有开启测评时为空
     *
     * @param schema 问卷内容
     * @return 分值 Map，Key 为题目 Key，Value 的 Key 为选项或矩阵列 Key
     */
    public static Map<String, Map<String, BigDecimal>> getOptionScoreMap(SurveySchema schema) {
        SurveyEvaluationConfig evaluation = schema.getEvaluation();
        if (evaluation == null || !Boolean.TRUE.equals(evaluation.getEnabled())) {
            return Collections.emptyMap();
        }
        // 只有按选项、按矩阵行计分时，选项才有分值
        return convertMap(filterList(evaluation.getItems(), item -> item.getScores() != null && StrUtil.equalsAny(
                        item.getMode(), SurveyScoreEngine.MODE_OPTION_SUM, SurveyScoreEngine.MODE_MATRIX_ROW)),
                SurveyEvaluationItem::getQuestionKey, SurveyEvaluationItem::getScores);
    }

    /**
     * 构建两级表头，固定列在前、题目列在后
     *
     * @param baseColumns 固定列列表
     * @param questionColumns 题目列列表
     * @return 表头
     */
    public static List<List<String>> buildHeads(List<BaseColumn> baseColumns, List<QuestionColumn> questionColumns) {
        List<List<String>> heads = convertList(baseColumns, column -> Arrays.asList(column.title, column.title));
        questionColumns.forEach(column -> heads.add(convertList(column.heads, ExcelUtils::toSafeText)));
        return heads;
    }

    /**
     * 构建一份答卷的数据行
     *
     * @param answer 答卷
     * @param baseColumns 固定列列表
     * @param questionColumns 题目列列表
     * @param questionMap 答卷所属版本的题目，Key 为题目 Key
     * @param scoreMap 答卷所属版本的选项分值，参见 {@link #getOptionScoreMap(SurveySchema)}；不按分值导出时为空
     * @return 行数据，顺序同表头
     */
    public static List<Object> buildRow(SurveyAnswerRespVO answer, List<BaseColumn> baseColumns,
                                        List<QuestionColumn> questionColumns, Map<String, SurveyQuestion> questionMap,
                                        Map<String, Map<String, BigDecimal>> scoreMap) {
        List<Object> row = new ArrayList<>(baseColumns.size() + questionColumns.size());
        baseColumns.forEach(column -> row.add(column.valueFunction.apply(answer)));
        // 选项文案按答卷所属版本翻译
        for (QuestionColumn column : questionColumns) {
            SurveyQuestion question = questionMap.get(column.questionKey);
            Object value = question != null ? answer.getAnswers().get(column.questionKey) : null;
            row.add(value != null ? column.valueFunction.apply(question,
                    scoreMap.getOrDefault(column.questionKey, Collections.emptyMap()), value) : null);
        }
        return ExcelUtils.toSafeRow(row);
    }

    /**
     * 写入 CSV 表头；带 UTF-8 BOM，避免 Excel 打开时中文乱码
     *
     * @param writer 输出，需使用 UTF-8 编码
     * @param heads 两级表头，参见 {@link #buildHeads(List, List)}
     */
    public static void writeCsvHeads(Writer writer, List<List<String>> heads) throws IOException {
        writer.write("\uFEFF");
        // 两级表头合并为一行，相同时只保留一个
        writeCsvLine(writer, convertList(heads, head -> StrUtil.join(" - ", new LinkedHashSet<>(head))));
    }

    /**
     * 写入 CSV 数据行；可分批多次调用
     *
     * @param writer 输出，需使用 UTF-8 编码
     * @param rows 数据行，参见 {@link #buildRow}；公式注入已在构建表头与数据行时处理
     */
    public static void writeCsvRows(Writer writer, List<List<Object>> rows) throws IOException {
        for (List<Object> row : rows) {
            writeCsvLine(writer, row);
        }
    }

    /**
     * 写入一行 CSV，按 RFC 4180 转义：含逗号、引号、换行的单元格用双引号包裹，内部的双引号写两遍
     */
    static void writeCsvLine(Writer writer, List<?> cells) throws IOException {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                writer.write(',');
            }
            String text = SurveyValueUtils.toText(cells.get(i));
            writer.write(StrUtil.containsAny(text, ',', '"', '\r', '\n')
                    ? '"' + text.replace("\"", "\"\"") + '"' : text);
        }
        writer.write("\r\n");
    }

    // ==================== 附件 ZIP ====================

    /**
     * 获得附件类题目在压缩包里的名称；题号同答卷列表，已删除的题目不在最新题序里，用 Key 代替
     *
     * @param questions 跨版本合并后的题目
     * @return 名称 Map，Key 为题目 Key
     */
    public static Map<String, String> getAttachmentQuestionNameMap(Collection<SurveyMergedQuestionRespBO> questions) {
        Map<String, String> names = new LinkedHashMap<>();
        int no = 0;
        for (SurveyMergedQuestionRespBO merged : questions) {
            SurveyQuestion question = merged.getQuestion();
            no++;
            if (isAttachmentQuestion(question)) {
                names.put(question.getKey(), merged.getRemoved() ? question.getKey() : "第" + no + "题");
            }
        }
        return names;
    }

    /**
     * 判断是否为包含附件的题目
     */
    private static boolean isAttachmentQuestion(SurveyQuestion question) {
        return question != null && StrUtil.equalsAny(question.getType(),
                SurveyQuestionTypeEnum.UPLOAD.getType(), SurveyQuestionTypeEnum.SIGNATURE.getType());
    }

    /**
     * 构建导出文件名：问卷标题、类型与导出时间
     *
     * @param survey 问卷
     * @param suffix 类型
     * @param extension 扩展名，带点
     * @return 文件名
     */
    public static String buildFilename(SurveyDO survey, String suffix, String extension) {
        return getFilenameTitle(survey) + "_" + suffix + "_"
                + LocalDateTimeUtil.format(LocalDateTime.now(), DatePattern.PURE_DATETIME_PATTERN) + extension;
    }

    /**
     * 获得文件名中的问卷标题：去掉非法字符，过长时截断
     *
     * @param survey 问卷
     * @return 标题；没有可用的字符时为「问卷」
     */
    public static String getFilenameTitle(SurveyDO survey) {
        String title = StrUtil.blankToDefault(
                FileUtil.cleanInvalid(SurveyAnswerUtils.toSingleLineText(survey.getTitle())), "问卷");
        return StrUtil.maxLength(title, 50);
    }

}
