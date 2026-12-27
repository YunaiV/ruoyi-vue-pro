package cn.iocoder.yudao.module.survey.framework.engine.core.answer;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyOption;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.score.SurveyScoreResult;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyTextUtils;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 答卷明细投影器：将答案展开为内存中的 {@link SurveyItem}
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyItemProjector {

    /**
     * 超长文本的列标记，只计入作答人数，原文仍在答案 JSON
     */
    public static final String COL_LONG = "#long";
    /**
     * 文件数量的列标记
     */
    public static final String COL_COUNT = "#count";

    public static final String COL_SCORE = "score";
    public static final String COL_LEVEL = "level";
    public static final String COL_RATE = "rate";

    /**
     * value 列的最大码点数
     */
    private static final int VALUE_MAX_LENGTH = 128;
    /**
     * num_value 列的小数位
     */
    private static final int NUMBER_SCALE = 4;
    /**
     * 参与投影的最大作答时长，单位：秒
     */
    private static final int DURATION_MAX = 86400;

    /**
     * 投影答案
     *
     * @param schema 问卷内容
     * @param answers 清洗后的答案，隐藏题不应传入
     * @return 投影行，按题序
     */
    public static List<SurveyItem> project(SurveySchema schema, Map<String, Object> answers) {
        List<SurveyItem> items = new ArrayList<>();
        SurveySchemaUtils.getQuestionMap(schema).forEach((key, question) -> {
            Object answer = SurveyAnswerNormalizer.normalize(question, answers.get(key));
            if (answer != null) {
                projectQuestion(items, question, answer);
            }
        });
        return items;
    }

    /**
     * 投影系统键
     */
    public static List<SurveyItem> projectSystem(SurveySystemItemContext context) {
        List<SurveyItem> items = new ArrayList<>();
        boolean anonymous = Boolean.TRUE.equals(context.getAnonymous());
        addText(items, SurveySystemKeyEnum.CHANNEL.getKey(), "", "", StrUtil.blankToDefault(context.getChannelCode(), "default"));
        Integer duration = context.getDuration();
        if (duration != null && duration >= 0 && duration <= DURATION_MAX) {
            addNumber(items, SurveySystemKeyEnum.DURATION.getKey(), "", "", BigDecimal.valueOf(duration));
        }
        if (!anonymous && context.getDevice() != null) {
            addText(items, SurveySystemKeyEnum.DEVICE.getKey(), "", "", String.valueOf(context.getDevice()));
        }
        if (!anonymous && Boolean.TRUE.equals(context.getInternal()) && context.getDeptId() != null) {
            addText(items, SurveySystemKeyEnum.DEPT.getKey(), "", "", String.valueOf(context.getDeptId()));
        }
        SurveyScoreResult score = context.getScore();
        if (score != null) {
            addNumber(items, SurveySystemKeyEnum.TOTAL.getKey(), "", COL_SCORE, score.getTotal());
            if (StrUtil.isNotEmpty(score.getLevelKey())) {
                addText(items, SurveySystemKeyEnum.TOTAL.getKey(), "", COL_LEVEL, score.getLevelKey());
            }
            for (SurveyScoreResult.Dimension dimension : CollUtil.emptyIfNull(score.getDimensions())) {
                addNumber(items, SurveySystemKeyEnum.DIM.getKey(), dimension.getKey(), COL_SCORE, dimension.getScore());
                if (dimension.getRate() != null) {
                    addNumber(items, SurveySystemKeyEnum.DIM.getKey(), dimension.getKey(), COL_RATE, dimension.getRate());
                }
            }
        }
        return items;
    }

    /**
     * 单份答卷的理论最大投影行数，含系统键
     */
    public static int maxRowCount(SurveySchema schema) {
        long count = 4; // 渠道、时长、设备、部门各 1 行
        if (schema.getEvaluation() != null && Boolean.TRUE.equals(schema.getEvaluation().getEnabled())) {
            count += 2 + 2L * CollUtil.size(schema.getEvaluation().getDimensions());
        }
        for (SurveyQuestion question : CollUtil.emptyIfNull(schema.getQuestions())) {
            count += maxRowCount(question);
        }
        return (int) Math.min(count, Integer.MAX_VALUE);
    }

    /**
     * 单题的理论最大投影行数
     */
    public static long maxRowCount(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null || type.isStatic()) {
            return 0;
        }
        long rows = CollUtil.size(question.getRows());
        switch (type) {
            case CHECKBOX:
            case IMAGE_CHECKBOX:
            case SELECT_CHECKBOX:
                int maxSelect = getIntProp(question, "maxSelect", 0);
                int optionCount = CollUtil.size(question.getOptions());
                return maxSelect > 0 ? Math.min(maxSelect, optionCount) : optionCount;
            case SORT:
            case PROPORTION:
                return CollUtil.size(question.getOptions());
            case MULTI_BLANK:
            case HORZ_BLANK:
                return CollUtil.size(question.getBlanks());
            case CASCADER:
                return getDepth(question.getOptions());
            case ADDRESS:
                return getIntProp(question, "level", 3);
            case DATE_RANGE:
                return 2;
            case MATRIX_RADIO:
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return rows;
            case MATRIX_CHECKBOX:
                return rows * CollUtil.size(question.getCols());
            case MATRIX_INPUT:
            case MATRIX_NUMBER:
            case MATRIX_SELECT:
            case MATRIX_MIXED:
                return rows * getCellRowCount(question);
            case MATRIX_AUTO:
                return getMaxRows(question) * getCellRowCount(question);
            case SUBFORM:
                return getMaxRows(question) * CollUtil.emptyIfNull(question.getChildren()).stream()
                        .mapToLong(SurveyItemProjector::maxRowCount).sum();
            default:
                return 1;
        }
    }

    /**
     * 获得动态行题目的最大行数，不超过系统上限
     */
    private static long getMaxRows(SurveyQuestion question) {
        return Math.min(getIntProp(question, "maxRows", SurveyAnswerValidator.MAX_DYNAMIC_ROWS),
                SurveyAnswerValidator.MAX_DYNAMIC_ROWS);
    }

    /**
     * 一行单元格的最大投影行数，多选格按选项数计
     */
    private static long getCellRowCount(SurveyQuestion question) {
        return CollUtil.emptyIfNull(question.getCols()).stream()
                .mapToLong(col -> getCellType(question, col) == SurveyCellTypeEnum.CHECKBOX
                        ? getCellOptions(question, col).size() : 1).sum();
    }

    /**
     * 获得选项树的层级数
     */
    public static int getDepth(List<SurveyOption> options) {
        int depth = 0;
        for (SurveyOption option : CollUtil.emptyIfNull(options)) {
            depth = Math.max(depth, 1 + getDepth(option.getChildren()));
        }
        return depth;
    }

    /**
     * 按题型展开一道题的答案
     */
    private static void projectQuestion(List<SurveyItem> items, SurveyQuestion question, Object answer) {
        String key = question.getKey();
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type.isFixedMatrix()) {
            asMap(answer).forEach((rowKey, row) -> projectMatrixRow(items, question, type, rowKey, row));
            return;
        }
        switch (type) {
            case MATRIX_AUTO:
                List<Object> rows = asList(answer);
                for (int i = 0; i < rows.size(); i++) {
                    projectCells(items, question, question.getCols(), "#" + (i + 1), rows.get(i));
                }
                break;
            case SUBFORM:
                List<Object> entries = asList(answer);
                for (int i = 0; i < entries.size(); i++) {
                    for (SurveyQuestion child : question.getChildren()) {
                        Object value = asMap(entries.get(i)).get(child.getKey());
                        if (value != null) {
                            projectValue(items, key, "#" + (i + 1), child.getKey(), child, value);
                        }
                    }
                }
                break;
            case MULTI_BLANK:
            case HORZ_BLANK:
                projectCells(items, question, question.getBlanks(), "", answer);
                break;
            case CASCADER:
            case ADDRESS:
                List<Object> paths = asList(asMap(answer).get("paths"));
                for (int i = 0; i < paths.size(); i++) {
                    addText(items, key, "", "L" + (i + 1), toText(paths.get(i)));
                }
                break;
            case SORT:
                List<String> keys = asKeys(answer);
                for (int i = 0; i < keys.size(); i++) {
                    addNumber(items, key, "", keys.get(i), BigDecimal.valueOf(i + 1));
                }
                break;
            case PROPORTION:
                asMap(answer).forEach((optionKey, value) -> addNumber(items, key, "", optionKey, toDecimal(value)));
                break;
            case DATE_RANGE:
                addText(items, key, "", "start", toText(asMap(answer).get("start")));
                addText(items, key, "", "end", toText(asMap(answer).get("end")));
                break;
            case BOOKING:
                addText(items, key, "", toText(asMap(answer).get("date")), toText(asMap(answer).get("slot")));
                break;
            case UPLOAD:
                addNumber(items, key, "", COL_COUNT, BigDecimal.valueOf(asList(answer).size()));
                break;
            case SIGNATURE:
                addNumber(items, key, "", COL_COUNT, BigDecimal.ONE);
                break;
            case LOCATION:
                // 没有地址时投影空串：保留已答人数，且精确坐标不进入统计明细
                String addr = toText(asMap(answer).get("addr"));
                addText(items, key, "", "", SurveyTextUtils.isBlank(addr) ? "" : addr);
                break;
            default:
                projectValue(items, key, "", "", question, answer);
        }
    }

    /**
     * 投影单值题与子表单子题：选择类每个选中项 1 行，其余 1 行
     */
    private static void projectValue(List<SurveyItem> items, String questionKey, String rowKey, String colKey,
                                     SurveyQuestion question, Object answer) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type.isChoice()) {
            asKeys(asMap(answer).get("keys")).forEach(key -> addText(items, questionKey, rowKey, colKey, key));
        } else if (type.isNumber() || type == SurveyQuestionTypeEnum.FORMULA) {
            addNumber(items, questionKey, rowKey, colKey, toDecimal(answer));
        } else {
            addText(items, questionKey, rowKey, colKey, toText(answer));
        }
    }

    /**
     * 展开矩阵题一行的答案
     */
    private static void projectMatrixRow(List<SurveyItem> items, SurveyQuestion question, SurveyQuestionTypeEnum type,
                                         String rowKey, Object row) {
        switch (type) {
            case MATRIX_RADIO:
                addText(items, question.getKey(), rowKey, "", toText(row));
                break;
            case MATRIX_CHECKBOX:
                asKeys(row).forEach(colKey -> addText(items, question.getKey(), rowKey, "", colKey));
                break;
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                addNumber(items, question.getKey(), rowKey, "", toDecimal(row));
                break;
            default:
                projectCells(items, question, question.getCols(), rowKey, row);
        }
    }

    /**
     * 展开一行中各单元格的答案
     */
    private static void projectCells(List<SurveyItem> items, SurveyQuestion question, List<SurveyAxis> axes,
                                     String rowKey, Object cells) {
        for (SurveyAxis axis : CollUtil.emptyIfNull(axes)) {
            Object value = asMap(cells).get(axis.getKey());
            if (value == null) {
                continue;
            }
            SurveyCellTypeEnum cellType = getCellType(question, axis);
            if (cellType == SurveyCellTypeEnum.NUMBER) {
                addNumber(items, question.getKey(), rowKey, axis.getKey(), toDecimal(value));
            } else if (cellType == SurveyCellTypeEnum.CHECKBOX) {
                asKeys(value).forEach(key -> addText(items, question.getKey(), rowKey, axis.getKey(), key));
            } else {
                addText(items, question.getKey(), rowKey, axis.getKey(), toText(value));
            }
        }
    }

    /**
     * 添加文本明细，超过长度时只记录长文本标记
     */
    private static void addText(List<SurveyItem> items, String questionKey, String rowKey, String colKey, String value) {
        SurveyItem item = new SurveyItem().setQuestionKey(questionKey).setRowKey(rowKey).setColKey(colKey).setValue(value);
        if (SurveyTextUtils.getCodePointLength(value) > VALUE_MAX_LENGTH) {
            item.setColKey(COL_LONG).setValue("1");
        }
        items.add(item);
    }

    /**
     * 添加数字明细，超出存储范围时不写入数值列
     */
    private static void addNumber(List<SurveyItem> items, String questionKey, String rowKey, String colKey, BigDecimal value) {
        BigDecimal number = value.scale() > NUMBER_SCALE ? value.setScale(NUMBER_SCALE, RoundingMode.HALF_UP) : value;
        items.add(new SurveyItem().setQuestionKey(questionKey).setRowKey(rowKey).setColKey(colKey)
                .setValue(formatNumber(value)).setNumValue(isStorable(number) ? toCanonicalDecimal(number) : null));
    }

}
