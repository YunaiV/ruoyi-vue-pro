package cn.iocoder.yudao.module.survey.framework.ocr.core.client.util;

import cn.hutool.core.util.ReUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrFieldConstants;
import cn.iocoder.yudao.module.survey.enums.ocr.SurveyOcrSceneEnum;
import com.fasterxml.jackson.databind.JsonNode;
import lombok.experimental.UtilityClass;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 问卷 OCR 文本提取工具类，用于从识别文本中提取证照字段
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyOcrTextExtractor {

    /**
     * 日期，例如 1990-01-01、1990/1/1、1990 年 1 月 1 日、19900101
     */
    private static final Pattern DATE_PATTERN = Pattern.compile(
            "(?<!\\d)((?:19|20)\\d{2})(?:[-./年](\\d{1,2})[-./月](\\d{1,2})|(\\d{2})(\\d{2}))(?!\\d)");
    /**
     * Markdown 代码块中的内容
     */
    private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile("```(?:json)?\\s*(.*?)```", Pattern.DOTALL);

    // ========== 身份证 ==========

    private static final Pattern ID_NUMBER_PATTERN = Pattern.compile(
            "(?<!\\d)[1-9]\\d{5}(?:19|20)\\d{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12]\\d|3[01])\\d{3}[0-9Xx](?![0-9A-Za-z])");
    private static final Pattern NAME_PATTERN = Pattern.compile("姓\\s*名[：:\\s]*([^\\r\\n]+?)\\s*(?=性\\s*别|[\\r\\n]|$)");
    private static final Pattern GENDER_PATTERN = Pattern.compile("性\\s*别[：:\\s]*([男女])");
    private static final Pattern NATION_PATTERN = Pattern.compile("民\\s*族[：:\\s]*([\\u4e00-\\u9fa5]+?)(?=出\\s*生|[^\\u4e00-\\u9fa5]|$)");
    private static final Pattern BIRTH_DATE_PATTERN = Pattern.compile("出\\s*生(?:日期)?[：:\\s]*([\\d\\s年月日./-]+)");
    /**
     * 住址可能折为多行，取到「公民身份号码」或结尾为止
     */
    private static final Pattern ID_CARD_ADDRESS_PATTERN = Pattern.compile(
            "住\\s*址[：:\\s]*(.+?)(?=公民身份|身份证号|$)", Pattern.DOTALL);

    // ========== 营业执照 ==========

    private static final Pattern CREDIT_CODE_PATTERN = Pattern.compile(
            "(?<![0-9A-Z])[0-9A-HJ-NPQRTUWXY]{2}\\d{6}[0-9A-HJ-NPQRTUWXY]{10}(?![0-9A-Z])");
    private static final Pattern COMPANY_NAME_PATTERN = Pattern.compile("名\\s*称[：:\\s]*([^\\r\\n]+)");
    private static final Pattern LEGAL_PERSON_PATTERN = Pattern.compile(
            "(?:法\\s*定\\s*代\\s*表\\s*人|负\\s*责\\s*人|经\\s*营\\s*者)[：:\\s]*([^\\s，,；;]+)");
    private static final Pattern LICENSE_ADDRESS_PATTERN = Pattern.compile(
            "(?:住\\s*所|经\\s*营\\s*场\\s*所|地\\s*址)[：:\\s]*([^\\r\\n]+)");
    private static final Pattern REGISTER_DATE_PATTERN = Pattern.compile(
            "(?:成\\s*立|注\\s*册)\\s*日\\s*期[：:\\s]*([\\d\\s年月日./-]+)");

    // ========== 银行卡 ==========

    /**
     * 16 ~ 19 位银行卡号，数字之间可能有空格或短横线
     */
    private static final Pattern BANK_CARD_NO_PATTERN = Pattern.compile("(?<!\\d)[1-9](?:[ -]?\\d){15,18}(?!\\d)");
    private static final Pattern BANK_NAME_PATTERN = Pattern.compile("[\\u4e00-\\u9fa5]{2,12}银行");
    private static final Pattern CARD_TYPE_PATTERN = Pattern.compile("准贷记卡|贷记卡|借记卡|储蓄卡|信用卡|预付费卡");

    /**
     * 从识别文本中提取字段；文本为 JSON 时优先按字段名读取，其余按证照的版式匹配
     *
     * @param scene 识别场景
     * @param text 识别文本
     * @return 识别出的字段，不包含未识别到的字段
     */
    public static Map<String, String> extract(SurveyOcrSceneEnum scene, String text) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (StrUtil.isBlank(text)) {
            return fields;
        }
        if (scene == SurveyOcrSceneEnum.GENERAL_TEXT) {
            fields.put(SurveyOcrFieldConstants.TEXT, text.trim());
            return fields;
        }
        JsonNode root = parseJson(text);
        for (String field : scene.getFields()) {
            String value = root != null ? root.path(field).asText("") : null;
            if (StrUtil.isBlank(value)) {
                value = extractField(scene, field, text);
            } else if (isDateField(field)) {
                value = normalizeDate(value);
            }
            if (StrUtil.isNotBlank(value)) {
                fields.put(field, value.trim());
            }
        }
        return fields;
    }

    /**
     * 将日期统一为 yyyy-MM-dd
     *
     * @param text 日期文本，例如 1990 年 1 月 1 日、1990/1/1、19900101
     * @return 日期，没有合法日期时返回空
     */
    public static String normalizeDate(String text) {
        if (StrUtil.isBlank(text)) {
            return null;
        }
        Matcher matcher = DATE_PATTERN.matcher(StrUtil.cleanBlank(text));
        if (!matcher.find()) {
            return null;
        }
        String month = matcher.group(2) != null ? matcher.group(2) : matcher.group(4);
        String day = matcher.group(3) != null ? matcher.group(3) : matcher.group(5);
        try {
            return LocalDate.of(Integer.parseInt(matcher.group(1)), Integer.parseInt(month), Integer.parseInt(day)).toString();
        } catch (DateTimeException ex) {
            return null; // 例如识别为 2 月 30 日
        }
    }

    private static boolean isDateField(String field) {
        return SurveyOcrFieldConstants.BIRTH_DATE.equals(field) || SurveyOcrFieldConstants.REGISTER_DATE.equals(field);
    }

    private static JsonNode parseJson(String text) {
        String json = StrUtil.blankToDefault(ReUtil.getGroup1(CODE_BLOCK_PATTERN, text), text).trim();
        return JsonUtils.isJsonObject(json) ? JsonUtils.parseTreeQuietly(json) : null;
    }

    private static String extractField(SurveyOcrSceneEnum scene, String field, String text) {
        switch (field) {
            // 身份证
            case SurveyOcrFieldConstants.NAME:
                return ReUtil.getGroup1(NAME_PATTERN, text);
            case SurveyOcrFieldConstants.ID_NUMBER:
                return StrUtil.nullToEmpty(ReUtil.getGroup0(ID_NUMBER_PATTERN, text)).toUpperCase();
            case SurveyOcrFieldConstants.GENDER:
                return ReUtil.getGroup1(GENDER_PATTERN, text);
            case SurveyOcrFieldConstants.NATION:
                return ReUtil.getGroup1(NATION_PATTERN, text);
            case SurveyOcrFieldConstants.BIRTH_DATE:
                return normalizeDate(ReUtil.getGroup1(BIRTH_DATE_PATTERN, text));
            case SurveyOcrFieldConstants.ADDRESS:
                return scene == SurveyOcrSceneEnum.ID_CARD
                        ? StrUtil.removeAllLineBreaks(ReUtil.getGroup1(ID_CARD_ADDRESS_PATTERN, text))
                        : ReUtil.getGroup1(LICENSE_ADDRESS_PATTERN, text);
            // 营业执照
            case SurveyOcrFieldConstants.COMPANY_NAME:
                return ReUtil.getGroup1(COMPANY_NAME_PATTERN, text);
            case SurveyOcrFieldConstants.CREDIT_CODE:
                return ReUtil.getGroup0(CREDIT_CODE_PATTERN, text);
            case SurveyOcrFieldConstants.LEGAL_PERSON:
                return ReUtil.getGroup1(LEGAL_PERSON_PATTERN, text);
            case SurveyOcrFieldConstants.REGISTER_DATE:
                return normalizeDate(ReUtil.getGroup1(REGISTER_DATE_PATTERN, text));
            // 银行卡
            case SurveyOcrFieldConstants.BANK_CARD_NO:
                return StrUtil.removeAll(ReUtil.getGroup0(BANK_CARD_NO_PATTERN, text), ' ', '-');
            case SurveyOcrFieldConstants.BANK_NAME:
                return ReUtil.getGroup0(BANK_NAME_PATTERN, text);
            case SurveyOcrFieldConstants.CARD_TYPE:
                return ReUtil.getGroup0(CARD_TYPE_PATTERN, text);
            default:
                return null;
        }
    }

}
