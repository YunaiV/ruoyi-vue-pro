package cn.iocoder.yudao.module.survey.framework.engine.core.util;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyDateGranularityEnum;
import lombok.experimental.UtilityClass;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

/**
 * 问卷格式校验工具类
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyFormatUtils {

    /**
     * 文本格式：手机号
     */
    public static final String FORMAT_MOBILE = "mobile";
    /**
     * 文本格式：邮箱
     */
    public static final String FORMAT_EMAIL = "email";
    /**
     * 文本格式：数字
     */
    public static final String FORMAT_NUMBER = "number";
    /**
     * 文本格式：身份证号
     */
    public static final String FORMAT_ID_CARD = "id_card";
    /**
     * 文本格式：网址
     */
    public static final String FORMAT_URL = "url";
    /**
     * 选项补充内容、填空项支持的文本格式
     */
    public static final List<String> TEXT_FORMATS = Collections.unmodifiableList(Arrays.asList(
            FORMAT_MOBILE, FORMAT_EMAIL, FORMAT_NUMBER, FORMAT_ID_CARD, FORMAT_URL));

    /**
     * 题目、选项、行列 Key：字母开头，最长 32 位
     */
    private static final Pattern KEY_PATTERN = Pattern.compile("[a-zA-Z][a-zA-Z0-9_]{0,31}");
    /**
     * 颜色值，格式 #RRGGBB
     */
    private static final Pattern COLOR_PATTERN = Pattern.compile("#[0-9A-Fa-f]{6}");
    /**
     * 手机号：11 位，以 13~19 开头
     */
    private static final Pattern MOBILE_PATTERN = Pattern.compile("1[3-9]\\d{9}");
    /**
     * 邮箱
     */
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "[A-Za-z0-9._%+-]{1,64}@([A-Za-z0-9-]{1,63}\\.){1,8}[A-Za-z]{2,24}");
    /**
     * 18 位身份证号，末位为数字或大写 X
     */
    private static final Pattern ID_CARD_PATTERN = Pattern.compile("[1-9]\\d{16}[\\dX]");
    /**
     * http 或 https 地址，不含空白、引号与尖括号
     */
    private static final Pattern URL_PATTERN = Pattern.compile("[hH][tT][tT][pP][sS]?://[^\\x00-\\x20\\xA0\\x{3000}<>\"'`\\\\]+");
    /**
     * 日期，格式 yyyy-MM-dd
     */
    private static final Pattern DATE_PATTERN = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    /**
     * 时间，格式 HH:mm 或 HH:mm:ss
     */
    private static final Pattern TIME_PATTERN = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d(:[0-5]\\d)?");
    /**
     * 预约日期，格式 yyyyMMdd
     */
    private static final Pattern BOOKING_DATE_PATTERN = Pattern.compile("\\d{8}");
    /**
     * 预约时段，格式 HHmm-HHmm
     */
    private static final Pattern BOOKING_SLOT_PATTERN = Pattern.compile("([01]\\d|2[0-3])[0-5]\\d-([01]\\d|2[0-3])[0-5]\\d");

    /**
     * 地址开头的协议与域名
     */
    private static final Pattern URL_ORIGIN_PATTERN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9+.-]*://[^/?#]*");

    /**
     * 身份证号前 17 位的加权因子
     */
    private static final int[] ID_CARD_WEIGHTS = {7, 9, 10, 5, 8, 4, 2, 1, 6, 3, 7, 9, 10, 5, 8, 4, 2};
    /**
     * 身份证号的校验码，下标为加权和除以 11 的余数
     */
    private static final String ID_CARD_CHECK_CODES = "10X98765432";
    /**
     * 平年各月的天数，下标 0 为 1 月
     */
    private static final int[] MONTH_DAYS = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};

    /**
     * 可在浏览器中执行脚本的扩展名，不受题目配置影响，一律拒绝
     */
    private static final List<String> DENIED_EXTENSIONS = Arrays.asList("html", "htm", "svg", "js", "jsp");
    /**
     * 图片的扩展名
     */
    private static final List<String> IMAGE_EXTENSIONS = Arrays.asList("jpg", "jpeg", "png", "gif", "webp", "bmp");

    /**
     * 是否为合法的题目、选项、行列 Key
     */
    public static boolean isKey(String key) {
        return key != null && KEY_PATTERN.matcher(key).matches();
    }

    /**
     * 是否为颜色值，格式 #RRGGBB
     */
    public static boolean isColor(String color) {
        return color != null && COLOR_PATTERN.matcher(color).matches();
    }

    /**
     * 判断是否为手机号格式
     */
    public static boolean isMobile(String text) {
        return MOBILE_PATTERN.matcher(text).matches();
    }

    /**
     * 判断是否为邮箱格式
     */
    public static boolean isEmail(String text) {
        return EMAIL_PATTERN.matcher(text).matches();
    }

    /**
     * 是否为合法身份证号：18 位，出生日期与校验码正确
     */
    public static boolean isIdCard(String text) {
        if (!ID_CARD_PATTERN.matcher(text).matches() || !isCompactDate(text.substring(6, 14))) {
            return false;
        }
        int sum = 0;
        for (int i = 0; i < ID_CARD_WEIGHTS.length; i++) {
            sum += (text.charAt(i) - '0') * ID_CARD_WEIGHTS[i];
        }
        return ID_CARD_CHECK_CODES.charAt(sum % 11) == text.charAt(17);
    }

    /**
     * 是否为 http(s) 地址
     */
    public static boolean isUrl(String text) {
        return URL_PATTERN.matcher(text).matches();
    }

    /**
     * 判断文本是否符合指定格式
     *
     * @param format 文本格式，参见 {@link #TEXT_FORMATS}
     * @param text 文本
     * @return 是否符合；没有设置格式，或格式不支持时不限制
     */
    public static boolean isFormatMatched(String format, String text) {
        switch (StrUtil.nullToEmpty(format)) {
            case FORMAT_MOBILE:
                return isMobile(text);
            case FORMAT_EMAIL:
                return isEmail(text);
            case FORMAT_NUMBER:
                return SurveyValueUtils.toDecimal(text) != null;
            case FORMAT_ID_CARD:
                return isIdCard(text);
            case FORMAT_URL:
                return isUrl(text);
            default:
                return true;
        }
    }

    /**
     * 是否为真实存在的日期，格式 yyyy-MM-dd
     */
    public static boolean isDate(String text) {
        return DATE_PATTERN.matcher(text).matches() && isCompactDate(text.replace("-", ""));
    }

    /**
     * 是否为真实存在的日期，格式由填写粒度决定
     *
     * @param text 文本
     * @param granularity 填写粒度
     * @return 是否符合
     */
    public static boolean isDate(String text, SurveyDateGranularityEnum granularity) {
        if (text.length() != granularity.getPattern().length()) {
            return false;
        }
        switch (granularity) {
            case YEAR:
                return isDate(text + "-01-01");
            case MONTH:
                return isDate(text + "-01");
            case DATETIME:
                return isDate(text.substring(0, 10)) && text.charAt(10) == ' ' && isTime(text.substring(11));
            default:
                return isDate(text);
        }
    }

    /**
     * 比较两个日期的先后；粒度不同时，只比较两者共有的部分，例如 2026-01-31 与 2026-01-31 09:30:00 视为相同
     *
     * @param date 日期
     * @param other 另一个日期
     * @return 负数、0、正数分别表示早于、相同、晚于
     */
    public static int compareDate(String date, String other) {
        int length = Math.min(date.length(), other.length());
        return date.substring(0, length).compareTo(other.substring(0, length));
    }

    /**
     * 是否为时间，格式 HH:mm 或 HH:mm:ss
     */
    public static boolean isTime(String text) {
        return TIME_PATTERN.matcher(text).matches();
    }

    /**
     * 补齐时间的秒，便于按字符串比较先后
     */
    public static String padTime(String text) {
        return text.length() == 5 ? text + ":00" : text;
    }

    /**
     * 是否为预约日期，格式 yyyyMMdd
     */
    public static boolean isBookingDate(String text) {
        return BOOKING_DATE_PATTERN.matcher(text).matches() && isCompactDate(text);
    }

    /**
     * 是否为预约时段，格式 HHmm-HHmm，结束晚于开始
     */
    public static boolean isBookingSlot(String text) {
        return BOOKING_SLOT_PATTERN.matcher(text).matches()
                && text.substring(0, 4).compareTo(text.substring(5)) < 0;
    }

    /**
     * 扩展名是否允许上传
     *
     * @param url 文件地址
     * @param image 是否图片题
     * @param accept 题目允许的扩展名，可带前导点；为空时图片题取常见图片格式，文件题不限
     * @return 是否允许
     */
    public static boolean isAcceptedFile(String url, boolean image, List<String> accept) {
        String extension = getExtension(url);
        if (DENIED_EXTENSIONS.contains(extension)) {
            return false;
        }
        List<String> acceptExtensions = convertList(accept, item -> StrUtil.removePrefix(
                SurveyTextUtils.trimBlank(item).toLowerCase(Locale.ROOT), "."));
        acceptExtensions.removeIf(String::isEmpty);
        if (acceptExtensions.isEmpty()) {
            return !image || IMAGE_EXTENSIONS.contains(extension);
        }
        return acceptExtensions.contains(extension);
    }

    /**
     * 获得地址路径中的小写扩展名，不把域名后缀当成扩展名；没有时返回空串
     */
    public static String getExtension(String url) {
        String path = URL_ORIGIN_PATTERN.matcher(url).replaceFirst("").split("[?#]", 2)[0];
        String name = path.substring(path.lastIndexOf('/') + 1);
        int index = name.lastIndexOf('.');
        return index < 0 ? "" : name.substring(index + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 判断 yyyyMMdd 格式的日期是否真实存在
     */
    private static boolean isCompactDate(String text) {
        int year = Integer.parseInt(text.substring(0, 4));
        int month = Integer.parseInt(text.substring(4, 6));
        int day = Integer.parseInt(text.substring(6));
        if (year < 1 || month < 1 || month > 12 || day < 1) {
            return false;
        }
        boolean leap = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
        return day <= (month == 2 && leap ? 29 : MONTH_DAYS[month - 1]);
    }

}
