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
    public static final String COLUMN_LONG = "#long";
    /**
     * 文件数量的列标记
     */
    public static final String COLUMN_COUNT = "#count";

    /**
     * 测评得分的列标记，用于总分与维度
     */
    public static final String COLUMN_SCORE = "score";
    /**
     * 测评等级的列标记，用于总分
     */
    public static final String COLUMN_LEVEL = "level";
    /**
     * 测评得分率的列标记，用于维度
     */
    public static final String COLUMN_RATE = "rate";

    /**
     * value 的最大码点数
     */
    private static final int VALUE_MAX_LENGTH = 128;
    /**
     * numberValue 的小数位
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
            addNumber(items, SurveySystemKeyEnum.TOTAL.getKey(), "", COLUMN_SCORE, score.getTotal());
            if (StrUtil.isNotEmpty(score.getLevelKey())) {
                addText(items, SurveySystemKeyEnum.TOTAL.getKey(), "", COLUMN_LEVEL, score.getLevelKey());
            }
            for (SurveyScoreResult.Dimension dimension : CollUtil.emptyIfNull(score.getDimensions())) {
                addNumber(items, SurveySystemKeyEnum.DIM.getKey(), dimension.getKey(),
                        COLUMN_SCORE, dimension.getScore());
                if (dimension.getRate() != null) {
                    addNumber(items, SurveySystemKeyEnum.DIM.getKey(), dimension.getKey(),
                            COLUMN_RATE, dimension.getRate());
                }
            }
        }
        return items;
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
                Map<String, Object> pathLabels = asMap(asMap(answer).get("labels"));
                for (int i = 0; i < paths.size(); i++) {
                    addText(items, key, "", "L" + (i + 1), toText(paths.get(i)));
                    CollUtil.getLast(items).setLabel(StrUtil.emptyToNull(toText(pathLabels.get(toText(paths.get(i))))));
                }
                break;
            case USER_SELECT:
            case DEPT_SELECT:
                List<Object> ids = asList(asMap(answer).get("ids"));
                List<Object> names = asList(asMap(answer).get("names"));
                for (int i = 0; i < ids.size(); i++) {
                    addText(items, key, "", "", toText(ids.get(i)));
                    CollUtil.getLast(items).setLabel(toText(CollUtil.get(names, i)));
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
                addNumber(items, key, "", COLUMN_COUNT, BigDecimal.valueOf(asList(answer).size()));
                break;
            case SIGNATURE:
                addNumber(items, key, "", COLUMN_COUNT, BigDecimal.ONE);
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
     * 投影单值题与子表单子题：选择类每个选中项 1 行，其余 1 行；评分、NPS 只投影分值，不含补充说明
     */
    private static void projectValue(List<SurveyItem> items, String questionKey, String rowKey, String columnKey,
                                     SurveyQuestion question, Object answer) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type.isChoice()) {
            // 动态选项带上文案快照，选项删除后统计仍能展示文案
            Map<String, Object> labels = asMap(asMap(answer).get("labels"));
            asKeys(asMap(answer).get("keys")).forEach(key -> {
                addText(items, questionKey, rowKey, columnKey, key);
                CollUtil.getLast(items).setLabel(StrUtil.emptyToNull(toText(labels.get(key))));
            });
        } else if (type.isNumber() || type == SurveyQuestionTypeEnum.FORMULA) {
            addNumber(items, questionKey, rowKey, columnKey, getScoreValue(answer));
        } else {
            addText(items, questionKey, rowKey, columnKey, toText(answer));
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
                asKeys(row).forEach(columnKey -> addText(items, question.getKey(), rowKey, "", columnKey));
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
    private static void addText(List<SurveyItem> items, String questionKey, String rowKey,
                                String columnKey, String value) {
        SurveyItem item = new SurveyItem().setQuestionKey(questionKey).setRowKey(rowKey)
                .setColumnKey(columnKey).setValue(value);
        if (SurveyTextUtils.getCodePointLength(value) > VALUE_MAX_LENGTH) {
            item.setColumnKey(COLUMN_LONG).setLongColumnKey(columnKey).setValue("1");
        }
        items.add(item);
    }

    /**
     * 添加数字明细，超出存储范围时不写入数值列
     */
    private static void addNumber(List<SurveyItem> items, String questionKey, String rowKey,
                                  String columnKey, BigDecimal value) {
        BigDecimal number = value.scale() > NUMBER_SCALE ? value.setScale(NUMBER_SCALE, RoundingMode.HALF_UP) : value;
        items.add(new SurveyItem().setQuestionKey(questionKey).setRowKey(rowKey).setColumnKey(columnKey)
                .setValue(formatNumber(value)).setNumberValue(isStorable(number) ? toCanonicalDecimal(number) : null));
    }

}
