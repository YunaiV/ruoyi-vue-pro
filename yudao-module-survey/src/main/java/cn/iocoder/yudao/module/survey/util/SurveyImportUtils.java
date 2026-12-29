package cn.iocoder.yudao.module.survey.util;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportExcelVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.draft.SurveyQuestionImportRespVO;
import cn.iocoder.yudao.module.survey.controller.admin.survey.vo.survey.SurveyExportRespVO;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils;
import cn.iocoder.yudao.module.survey.service.survey.bo.SurveyQuestionBuildReqBO;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.survey.enums.ErrorCodeConstants.IMPORT_FILE_INVALID;

/**
 * 问卷导入导出工具类：问卷 JSON 与 Excel 题目的解析
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyImportUtils {

    /**
     * 导出文件的格式标识，导入时用于识别
     */
    public static final String FORMAT = "yudao-survey";
    /**
     * 导出文件的格式版本，结构不兼容时加 1
     */
    public static final Integer FORMAT_VERSION = 3;

    // ========== 问卷 JSON ==========

    /**
     * 解析导出的 JSON，并校验格式
     *
     * @param json 导出的 JSON 内容
     * @return 导出内容
     */
    public static SurveyExportRespVO parseExportJson(String json) {
        SurveyExportRespVO exportVO;
        try {
            exportVO = JsonUtils.parseObject(json, SurveyExportRespVO.class);
        } catch (RuntimeException ex) {
            throw exception(IMPORT_FILE_INVALID, "不是有效的问卷 JSON");
        }
        if (exportVO == null || ObjUtil.notEqual(exportVO.getFormat(), FORMAT)) {
            throw exception(IMPORT_FILE_INVALID, "不是有效的问卷 JSON");
        }
        if (ObjUtil.notEqual(exportVO.getFormatVersion(), FORMAT_VERSION)) {
            throw exception(IMPORT_FILE_INVALID, "不支持该格式版本");
        }
        return exportVO;
    }

    // ========== Excel 题目 ==========

    /**
     * 构建题目导入模板的示例数据
     *
     * @return 示例数据
     */
    public static List<SurveyQuestionImportExcelVO> buildQuestionTemplateList() {
        return Arrays.asList(
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.RADIO.getName())
                        .setTitle("您对本次服务是否满意？").setRequired("是").setOptions("非常满意\n满意\n一般\n不满意"),
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.SCALE.getName())
                        .setTitle("请为整体体验打分").setRequired("是").setMin("1").setMax("5"),
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.MATRIX_RADIO.getName())
                        .setTitle("请评价以下方面").setRequired("否").setOptions("好\n一般\n差").setRows("服务态度\n响应速度"),
                new SurveyQuestionImportExcelVO().setTypeName(SurveyQuestionTypeEnum.INPUT_TEXTAREA.getName())
                        .setTitle("您还有哪些建议？").setDescription("选填").setRequired("否"));
    }

    /**
     * 解析 Excel 题目，记录失败的行
     *
     * @param list Excel 数据
     * @return 题目与逐行错误
     */
    public static SurveyQuestionImportRespVO parseQuestionList(List<SurveyQuestionImportExcelVO> list) {
        List<SurveyQuestion> questions = new ArrayList<>();
        List<SurveyQuestionImportRespVO.RowError> errors = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            try {
                questions.add(SurveyContentUtils.buildQuestion(buildQuestionDraft(list.get(i))));
            } catch (IllegalArgumentException ex) {
                // 第 1 行为表头，数据从第 2 行开始
                errors.add(new SurveyQuestionImportRespVO.RowError().setRow(i + 2).setMessage(ex.getMessage()));
            }
        }
        return new SurveyQuestionImportRespVO().setQuestions(questions).setErrors(errors);
    }

    /**
     * 根据 Excel 行构建题目内容
     */
    private static SurveyQuestionBuildReqBO buildQuestionDraft(SurveyQuestionImportExcelVO row) {
        String typeName = StrUtil.trimToEmpty(row.getTypeName());
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.ofName(typeName);
        if (type == null) {
            throw new IllegalArgumentException(typeName.isEmpty() ? "题型不能为空" : "题型不支持：" + typeName);
        }
        String required = StrUtil.trimToEmpty(row.getRequired());
        if (!required.isEmpty() && !"是".equals(required) && !"否".equals(required)) {
            throw new IllegalArgumentException("是否必填只能为「是」或「否」");
        }
        return new SurveyQuestionBuildReqBO().setType(type.getType()).setTitle(row.getTitle())
                .setDescription(row.getDescription()).setRequired("是".equals(required))
                .setOptions(StrUtil.splitTrim(row.getOptions(), '\n')).setRows(StrUtil.splitTrim(row.getRows(), '\n'))
                .setMin(parseNumber(row.getMin(), "最小值")).setMax(parseNumber(row.getMax(), "最大值"));
    }

    /**
     * 解析普通十进制数字，空白时返回空；十六进制、带类型后缀与科学计数法的文本视为不是数字
     */
    private static BigDecimal parseNumber(String text, String name) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        BigDecimal number = SurveyValueUtils.toDecimal(text.trim());
        if (number == null) {
            throw new IllegalArgumentException(name + "必须是数字");
        }
        return number;
    }

}
