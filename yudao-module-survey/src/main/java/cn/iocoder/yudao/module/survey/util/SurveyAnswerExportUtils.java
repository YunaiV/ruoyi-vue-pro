package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.http.HttpUtils;
import cn.iocoder.yudao.framework.excel.core.util.ExcelUtils;
import cn.iocoder.yudao.module.survey.controller.admin.answer.vo.SurveyAnswerRespVO;
import cn.iocoder.yudao.module.survey.dal.dataobject.survey.SurveyDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveyAnswerStatusEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.answer.bo.SurveyMergedQuestionRespBO;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.*;

/**
 * 答卷导出工具类：构建 Excel 的动态列与附件清单
 *
 * @author 芋道源码
 */
@UtilityClass
@Slf4j
public class SurveyAnswerExportUtils {

    /**
     * 压缩包内文件名的最大长度；原始文件名来自答卷，过长时会导致整个压缩包写入失败
     */
    private static final int ATTACHMENT_NAME_MAX_LENGTH = 100;

    /**
     * 固定列
     *
     * @author 芋道源码
     */
    @Getter
    @AllArgsConstructor
    public static class BaseColumn {

        // TODO DONE @AI：变量；已补充 Javadoc 注释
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
     * 题目列
     *
     * @author 芋道源码
     */
    @Getter
    @AllArgsConstructor
    public static class QuestionColumn {

        // TODO DONE @AI：变量；已补充 Javadoc 注释
        /**
         * 题目 Key
         */
        private final String questionKey;
        /**
         * 多级表头
         */
        private final List<String> heads;
        /**
         * 取值函数：入参为答卷所属版本的题目、该题答案，返回 String 或 BigDecimal
         */
        private final BiFunction<SurveyQuestion, Object, Object> valueFunction;

    }

    /**
     * 答卷导出的动态列：跨版本合并后的题目按题型拆成一列或多列
     *
     * @author 芋道源码
     */
    @RequiredArgsConstructor
    private static class QuestionColumnBuilder {

        // TODO DONE @AI：变量；已补充 Javadoc 注释
        /**
         * 已删除的题目、选项、行列在表头中的标记
         */
        private static final String REMOVED_SUFFIX = "（已删除）";

        // TODO DONE @AI：变量；已补充 Javadoc 注释
        /**
         * 跨版本合并后的题目
         */
        private final Collection<SurveyMergedQuestionRespBO> questions;
        /**
         * 多选题是否按选项展开为 0、1 列
         */
        private final boolean expandMultiple;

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
                case CHECKBOX:
                case IMAGE_CHECKBOX:
                case SELECT_CHECKBOX:
                    if (expandMultiple) {
                        addMultipleChoice(merged);
                    } else {
                        addSingle(question, SurveyAnswerUtils::format);
                    }
                    break;
                case RATE:
                case SCALE:
                case NPS:
                case SLIDER:
                case INPUT_NUMBER:
                case FORMULA:
                    addSingle(question, (current, answer) -> toNumber(answer));
                    break;
                case DATE_RANGE:
                    add(question, "开始", (current, answer) -> SurveyValueUtils.toText(SurveyValueUtils.asMap(answer).get("start")));
                    add(question, "结束", (current, answer) -> SurveyValueUtils.toText(SurveyValueUtils.asMap(answer).get("end")));
                    break;
                case PROPORTION:
                    for (SurveyOption option : SurveyAnswerUtils.getOptions(question)) {
                        add(question, getSubTitle(option.getLabel(), merged.getRemovedOptionKeys().contains(option.getKey())),
                                (current, answer) -> toNumber(SurveyValueUtils.asMap(answer).get(option.getKey())));
                    }
                    break;
                case MULTI_BLANK:
                case HORZ_BLANK:
                    for (SurveyAxis blank : CollUtil.emptyIfNull(question.getBlanks())) {
                        add(question, getSubTitle(blank.getLabel(), merged.getRemovedColKeys().contains(blank.getKey())),
                                (current, answer) -> getCellValue(current, blank,
                                        SurveyValueUtils.asMap(answer).get(blank.getKey())));
                    }
                    break;
                case MATRIX_RADIO:
                case MATRIX_CHECKBOX:
                    addMatrixRows(merged, QuestionColumnBuilder::getMatrixChoiceText);
                    break;
                case MATRIX_SCALE:
                case MATRIX_RATE:
                case MATRIX_SLIDER:
                    addMatrixRows(merged, (current, value) -> toNumber(value));
                    break;
                case MATRIX_INPUT:
                case MATRIX_NUMBER:
                case MATRIX_SELECT:
                case MATRIX_MIXED:
                    addMatrixCells(merged);
                    break;
                default:
                    addSingle(question, SurveyAnswerUtils::format);
            }
        }

        /**
         * 多选按选项展开：选中为 1，未选为 0，没作答留空；「其他」的补充文本单独一列
         */
        private void addMultipleChoice(SurveyMergedQuestionRespBO merged) {
            SurveyQuestion question = merged.getQuestion();
            List<SurveyOption> options = SurveyAnswerUtils.getOptions(question);
            for (SurveyOption option : options) {
                add(question, getSubTitle(option.getLabel(), merged.getRemovedOptionKeys().contains(option.getKey())),
                        (current, answer) -> answer == null ? null
                                : SurveyAnswerUtils.getChoiceKeys(answer).contains(option.getKey())
                                ? BigDecimal.ONE : BigDecimal.ZERO);
            }
            if (Boolean.TRUE.equals(merged.getHistoryOther())
                    || CollUtil.contains(options, option -> Boolean.TRUE.equals(option.getOther()))) {
                add(question, "补充文本", (current, answer) -> StrUtil.join("，", convertList(
                        SurveyValueUtils.asMap(SurveyValueUtils.asMap(answer).get("texts")).values(), SurveyValueUtils::toText)));
            }
        }

        /**
         * 矩阵每行一列
         */
        private void addMatrixRows(SurveyMergedQuestionRespBO merged, BiFunction<SurveyQuestion, Object, Object> function) {
            for (SurveyAxis row : CollUtil.emptyIfNull(merged.getQuestion().getRows())) {
                add(merged.getQuestion(), getSubTitle(row.getLabel(), merged.getRemovedRowKeys().contains(row.getKey())),
                        (current, answer) -> function.apply(current, SurveyValueUtils.asMap(answer).get(row.getKey())));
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
                            || merged.getRemovedColKeys().contains(col.getKey());
                    String label = SurveyAnswerUtils.toSingleLineText(row.getLabel()) + " - "
                            + SurveyAnswerUtils.toSingleLineText(col.getLabel());
                    add(question, getSubTitle(label, removed), (current, answer) ->
                            getCellValue(current, col, SurveyValueUtils.asMap(
                                    SurveyValueUtils.asMap(answer).get(row.getKey())).get(col.getKey())));
                }
            }
        }

        /**
         * 整题一列，两级表头相同
         */
        private void addSingle(SurveyQuestion question, BiFunction<SurveyQuestion, Object, Object> function) {
            columns.add(new QuestionColumn(question.getKey(), Arrays.asList(title, title), function));
        }

        /**
         * 添加带二级表头的列
         */
        private void add(SurveyQuestion question, String subTitle, BiFunction<SurveyQuestion, Object, Object> function) {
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
         * 矩阵单选、多选的一行：列当作选项翻译
         */
        private static Object getMatrixChoiceText(SurveyQuestion question, Object value) {
            List<SurveyOption> options = SurveyAnswerUtils.getColAsOptions(question);
            return StrUtil.join("，", convertList(SurveyAnswerUtils.getChoiceKeys(value),
                    key -> SurveyAnswerUtils.getOptionLabel(options, key)));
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

        // TODO DONE @AI：变量；已补充 Javadoc 注释
        /**
         * 附件地址，不带查询串
         */
        private final String url;
        /**
         * 压缩包内的路径
         */
        private final String entryName;

    }

    // ==================== 答卷 Excel ====================

    /**
     * 构建固定列；匿名问卷不输出答卷编号、渠道、提交人、部门、开始时间、IP、浏览器标识与外部参数
     *
     * @param survey 问卷
     * @param anonymous 答卷是否按匿名处理
     * @param evaluation 是否存在开启测评的版本
     * @return 固定列列表
     */
    public static List<BaseColumn> buildBaseColumns(SurveyDO survey, boolean anonymous, boolean evaluation) {
        Map<String, String> channelNames = SurveySettingUtils.getChannelNameMap(survey.getChannels());
        List<BaseColumn> columns = new ArrayList<>();
        if (!anonymous) {
            // 编号输出为文本，避免超出 Excel 数值精度
            columns.add(new BaseColumn("答卷编号", answer -> String.valueOf(answer.getId())));
        }
        columns.add(new BaseColumn("问卷版本", answer -> toDecimal(answer.getVersion())));
        columns.add(new BaseColumn("状态", answer -> getStatusName(answer.getStatus())));
        if (!anonymous) {
            columns.add(new BaseColumn("渠道", answer ->
                    channelNames.getOrDefault(answer.getChannelCode(), answer.getChannelCode())));
            columns.add(new BaseColumn("提交人", SurveyAnswerRespVO::getUserName));
            columns.add(new BaseColumn("部门", SurveyAnswerRespVO::getDeptName));
            columns.add(new BaseColumn("开始时间", answer ->
                    LocalDateTimeUtil.format(answer.getStartTime(), DatePattern.NORM_DATETIME_PATTERN)));
        }
        columns.add(new BaseColumn("提交时间", answer -> LocalDateTimeUtil.format(answer.getEndTime(),
                anonymous ? DatePattern.NORM_DATE_PATTERN : DatePattern.NORM_DATETIME_PATTERN)));
        columns.add(new BaseColumn("用时（秒）", answer -> toDecimal(answer.getDuration())));
        if (!anonymous) {
            columns.add(new BaseColumn("IP", SurveyAnswerRespVO::getUserIp));
            columns.add(new BaseColumn("浏览器标识", SurveyAnswerRespVO::getUserAgent));
            columns.add(new BaseColumn("外部参数", SurveyAnswerRespVO::getExtValue));
        }
        if (evaluation) {
            columns.add(new BaseColumn("测评总分", SurveyAnswerRespVO::getTotalScore));
            columns.add(new BaseColumn("测评等级", SurveyAnswerRespVO::getLevelName));
        }
        columns.add(new BaseColumn("审核备注", SurveyAnswerRespVO::getReviewRemark));
        return columns;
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
     * 构建题目列，按题型拆成一列或多列
     *
     * @param questions 跨版本合并后的题目
     * @param expandMultiple 多选题是否按选项展开为 0、1 列
     * @return 题目列列表
     */
    public static List<QuestionColumn> buildQuestionColumns(Collection<SurveyMergedQuestionRespBO> questions,
                                                            boolean expandMultiple) {
        return new QuestionColumnBuilder(questions, expandMultiple).build();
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
     * 构建一份答卷的 Excel 行
     *
     * @param answer 答卷
     * @param baseColumns 固定列列表
     * @param questionColumns 题目列列表
     * @param questionMap 答卷所属版本的题目，Key 为题目 Key
     * @return 行数据，顺序同表头
     */
    public static List<Object> buildRow(SurveyAnswerRespVO answer, List<BaseColumn> baseColumns,
                                        List<QuestionColumn> questionColumns, Map<String, SurveyQuestion> questionMap) {
        List<Object> row = new ArrayList<>(baseColumns.size() + questionColumns.size());
        baseColumns.forEach(column -> row.add(column.valueFunction.apply(answer)));
        // 选项文案按答卷所属版本翻译
        for (QuestionColumn column : questionColumns) {
            SurveyQuestion question = questionMap.get(column.questionKey);
            Object value = question != null ? answer.getAnswers().get(column.questionKey) : null;
            row.add(value != null ? column.valueFunction.apply(question, value) : null);
        }
        return ExcelUtils.toSafeRow(row);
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
     * 收集一道题的附件
     *
     * @param attachments 附件列表，新增的附件追加在末尾
     * @param entryNames 压缩包内已使用的路径
     * @param surveyId 问卷编号
     * @param question 答卷所属版本的题目，可为空
     * @param answer 该题答案，可为空
     * @param prefix 压缩包内的路径前缀，含答卷目录与题号
     * @param anonymous 答卷是否按匿名处理
     */
    public static void addAttachments(List<Attachment> attachments, Set<String> entryNames, Long surveyId,
                                      SurveyQuestion question, Object answer, String prefix, boolean anonymous) {
        if (!isAttachmentQuestion(question) || answer == null) {
            return;
        }
        List<Object> files = SurveyQuestionTypeEnum.UPLOAD.getType().equals(question.getType()) ? SurveyValueUtils.asList(answer)
                : Collections.singletonList(Collections.singletonMap("url", answer));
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
            String extension = FileUtil.extName(url);
            String defaultName = (i + 1) + (StrUtil.isNotEmpty(extension) ? "." + extension : "");
            // 只取文件名部分，避免解压时越出目录；过长时保留末尾，扩展名不丢
            String originalName = FileUtil.cleanInvalid(FileUtil.getName(SurveyValueUtils.toText(item.get("name"))));
            String name = anonymous ? defaultName : StrUtil.blankToDefault(
                    StrUtil.subSufByLength(originalName, ATTACHMENT_NAME_MAX_LENGTH), defaultName);
            String entryName = prefix + "_" + name;
            for (int no = 2; !entryNames.add(entryName); no++) {
                entryName = prefix + "_" + no + "_" + name;
            }
            attachments.add(new Attachment(url, entryName));
        }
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
        String title = StrUtil.blankToDefault(
                FileUtil.cleanInvalid(SurveyAnswerUtils.toSingleLineText(survey.getTitle())), "问卷");
        return StrUtil.maxLength(title, 50) + "_" + suffix + "_"
                + LocalDateTimeUtil.format(LocalDateTime.now(), DatePattern.PURE_DATETIME_PATTERN) + extension;
    }

}
