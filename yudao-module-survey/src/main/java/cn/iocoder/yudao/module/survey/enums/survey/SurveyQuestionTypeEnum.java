package cn.iocoder.yudao.module.survey.enums.survey;

import cn.hutool.core.util.ArrayUtil;
import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * 问卷题型枚举，47 种可答题型与 3 种版式节点
 *
 * @author 芋道源码
 */
@Getter
@AllArgsConstructor
public enum SurveyQuestionTypeEnum implements ArrayValuable<String> {

    INPUT_TEXT("input_text", "Input", "单行文本"),
    INPUT_TEXTAREA("input_textarea", "Input", "多行文本"),
    INPUT_NUMBER("input_number", "Input", "数字"),
    INPUT_MOBILE("input_mobile", "Input", "手机号"),
    INPUT_EMAIL("input_email", "Input", "邮箱"),
    INPUT_ID_CARD("input_id_card", "Input", "身份证"),
    COLOR("color", "Input", "颜色选择"),
    MULTI_BLANK("multi_blank", "MultiBlank", "多项填空"),
    HORZ_BLANK("horz_blank", "MultiBlank", "横向填空"),
    RADIO("radio", "Choice", "单选"),
    CHECKBOX("checkbox", "Choice", "多选"),
    IMAGE_RADIO("image_radio", "Choice", "图片单选"),
    IMAGE_CHECKBOX("image_checkbox", "Choice", "图片多选"),
    IMAGE_HOTSPOT("image_hotspot", "Choice", "图片热点"),
    BOOLEAN("boolean", "Choice", "判断"),
    SELECT_RADIO("select_radio", "Select", "下拉单选"),
    SELECT_CHECKBOX("select_checkbox", "Select", "下拉多选"),
    CASCADER("cascader", "Select", "级联"),
    ADDRESS("address", "Select", "省市区"),
    USER_SELECT("user_select", "Select", "成员选择"),
    DEPT_SELECT("dept_select", "Select", "部门选择"),
    RATE("rate", "Rate", "星级评分"),
    SCALE("scale", "Rate", "量表"),
    NPS("nps", "Rate", "NPS"),
    SLIDER("slider", "Rate", "滑块"),
    SORT("sort", "Sort", "排序"),
    PROPORTION("proportion", "Sort", "比重"),
    DATE("date", "DateTime", "日期"),
    TIME("time", "DateTime", "时间"),
    DATE_RANGE("date_range", "DateTime", "日期区间"),
    MATRIX_RADIO("matrix_radio", "Matrix", "矩阵单选"),
    MATRIX_CHECKBOX("matrix_checkbox", "Matrix", "矩阵多选"),
    MATRIX_SCALE("matrix_scale", "Matrix", "矩阵量表"),
    MATRIX_RATE("matrix_rate", "Matrix", "矩阵评分"),
    MATRIX_SLIDER("matrix_slider", "Matrix", "矩阵滑块"),
    MATRIX_INPUT("matrix_input", "Matrix", "矩阵填空"),
    MATRIX_NUMBER("matrix_number", "Matrix", "矩阵数值"),
    MATRIX_SELECT("matrix_select", "Matrix", "矩阵下拉"),
    MATRIX_MIXED("matrix_mixed", "Matrix", "矩阵组合"),
    MATRIX_AUTO("matrix_auto", "Matrix", "自增矩阵"),
    SUBFORM("subform", "Subform", "子表单"),
    BOOKING("booking", "Booking", "预约时段"),
    FORMULA("formula", "Formula", "公式"),
    RANDOM_NUMBER("random_number", "RandomNumber", "随机编号"),
    UPLOAD("upload", "Upload", "文件上传"),
    SIGNATURE("signature", "Signature", "手写签名"),
    LOCATION("location", "Location", "地理定位"),
    DESCRIPTION("description", "Static", "图文说明"),
    CAROUSEL("carousel", "Static", "图片轮播"),
    PAGE_BREAK("page_break", "Static", "分页符");

    public static final String[] ARRAYS = Arrays.stream(values()).map(SurveyQuestionTypeEnum::getType).toArray(String[]::new);

    /**
     * 题型编码
     */
    private final String type;
    /**
     * 组件分组
     */
    private final String component;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

    public static SurveyQuestionTypeEnum of(String type) {
        return ArrayUtil.firstMatch(item -> item.getType().equals(type), values());
    }

    /**
     * 按名字获得题型
     *
     * @param name 题型名字
     * @return 题型；名字未知时返回空
     */
    public static SurveyQuestionTypeEnum ofName(String name) {
        return ArrayUtil.firstMatch(item -> item.getName().equals(name), values());
    }

    /**
     * 是否为静态展示题，不收集答案
     *
     * @return 是否静态
     */
    public boolean isStatic() {
        return this == DESCRIPTION || this == CAROUSEL || this == PAGE_BREAK;
    }

    /**
     * 是否为单选类，答案为只含 1 个 Key 的 {keys, texts}；图片热点由题目属性决定单选或多选，不在此列
     */
    public boolean isSingleChoice() {
        return this == RADIO || this == IMAGE_RADIO || this == BOOLEAN || this == SELECT_RADIO;
    }

    /**
     * 是否为多选类，答案为 {keys, texts}；图片热点由题目属性决定单选或多选，不在此列
     */
    public boolean isMultiChoice() {
        return this == CHECKBOX || this == IMAGE_CHECKBOX || this == SELECT_CHECKBOX;
    }

    /**
     * 是否为选择类，包含单选类、多选类与图片热点
     */
    public boolean isChoice() {
        return isSingleChoice() || isMultiChoice() || this == IMAGE_HOTSPOT;
    }

    /**
     * 是否支持动态选项，即选项来自系统字典或外部接口；级联只支持外部接口，系统字典没有层级
     */
    public boolean isDynamicOptionSupported() {
        return isListChoice() || this == CASCADER;
    }

    /**
     * 是否为列表形式的单选、多选，不含图片类与判断
     */
    private boolean isListChoice() {
        return this == RADIO || this == CHECKBOX || this == SELECT_RADIO || this == SELECT_CHECKBOX;
    }

    /**
     * 是否支持设置交叉配额
     */
    public boolean isCrossQuotaSupported() {
        return isListChoice();
    }

    /**
     * 是否可作为 set_value 的目标题：支持单选、多选、单行与多行文本、单个数值的题型
     */
    public boolean isSetValueSupported() {
        return isSingleChoice() || isMultiChoice() || this == INPUT_TEXT || this == INPUT_TEXTAREA || isNumber();
    }

    /**
     * 是否支持 OCR 识图填表
     */
    public boolean isOcrSupported() {
        return this == UPLOAD || this == INPUT_TEXT || this == INPUT_TEXTAREA;
    }

    /**
     * 是否可作为 OCR 字段的回填目标题
     */
    public boolean isOcrTarget() {
        return this == INPUT_TEXT || this == INPUT_TEXTAREA || this == INPUT_ID_CARD || this == INPUT_NUMBER
                || this == RADIO || this == SELECT_RADIO || this == DATE;
    }

    /**
     * 是否为单个数值的题型，不含公式
     */
    public boolean isNumber() {
        return this == INPUT_NUMBER || this == RATE || this == SCALE || this == NPS || this == SLIDER;
    }

    /**
     * 是否为单段文本的题型，含答案为色值的颜色选择
     */
    public boolean isText() {
        return this == INPUT_TEXT || this == INPUT_TEXTAREA || this == COLOR || isPii();
    }

    /**
     * 是否为个人敏感信息，禁止公开统计
     */
    public boolean isPii() {
        return this == INPUT_MOBILE || this == INPUT_EMAIL || this == INPUT_ID_CARD;
    }

    /**
     * 是否为成员、部门选择题，答案为 {ids, names}；只支持内部员工填写
     */
    public boolean isOrganizationSelect() {
        return this == USER_SELECT || this == DEPT_SELECT;
    }

    /**
     * 是否由服务端生成答案，不校验填写人提交的内容
     */
    public boolean isServerGenerated() {
        return this == FORMULA || this == RANDOM_NUMBER;
    }

    /**
     * 是否为固定行的矩阵，不含自增矩阵
     */
    public boolean isFixedMatrix() {
        return "Matrix".equals(component) && this != MATRIX_AUTO;
    }

    /**
     * 是否可被 Piping 引用
     */
    public boolean isPipeable() {
        return isText() || isNumber() || isChoice() || this == FORMULA || this == DATE || this == TIME
                || this == DATE_RANGE || this == CASCADER || this == ADDRESS || this == BOOKING
                || isOrganizationSelect();
    }

    /**
     * 是否可作为 show_options 的源题
     */
    public boolean isCarrySource() {
        return isChoice() && this != BOOLEAN;
    }

    /**
     * 是否可作为 show_options 作用于选项时的目标题
     */
    public boolean isCarryOptionTarget() {
        return isCarrySource() || this == SORT || this == PROPORTION;
    }

    /**
     * 是否可作为子表单的子题
     */
    public boolean isSubformChild() {
        switch (this) {
            case INPUT_TEXT:
            case INPUT_TEXTAREA:
            case INPUT_NUMBER:
            case INPUT_MOBILE:
            case INPUT_EMAIL:
            case RADIO:
            case CHECKBOX:
            case SELECT_RADIO:
            case DATE:
            case TIME:
                return true;
            default:
                return false;
        }
    }

    /**
     * 是否可公开投票结果：仅支持选择题、评分题、排序题与矩阵选择、评分题
     *
     * @param type 题型编码
     * @return 是否可公开；题型未知时返回 false
     */
    public static boolean isVotable(String type) {
        SurveyQuestionTypeEnum typeEnum = of(type);
        if (typeEnum == null) {
            return false;
        }
        switch (typeEnum) {
            case RATE:
            case SCALE:
            case NPS:
            case SLIDER:
            case SORT:
            case MATRIX_RADIO:
            case MATRIX_CHECKBOX:
            case MATRIX_SCALE:
            case MATRIX_RATE:
                return true;
            default:
                return typeEnum.isChoice();
        }
    }

    /**
     * 是否支持在作答页展示实时票数：只支持平铺选项的单选、多选
     */
    public boolean isVoteStatSupported() {
        return this == RADIO || this == CHECKBOX || this == IMAGE_RADIO || this == IMAGE_CHECKBOX;
    }

    /**
     * 是否支持设置默认值
     */
    public boolean isDefaultValueSupported() {
        return this == INPUT_TEXT || this == INPUT_TEXTAREA || this == INPUT_NUMBER || this == SLIDER || this == RATE
                || this == DATE || this == TIME || this == COLOR || isListChoice();
    }

    /**
     * 是否支持「答案不可重复」：只支持单值输入的题型
     *
     * @param type 题型编码
     * @return 是否支持；题型未知时返回 false
     */
    public static boolean isNotRepeatSupported(String type) {
        SurveyQuestionTypeEnum typeEnum = of(type);
        return typeEnum != null && (typeEnum == INPUT_TEXT || typeEnum == INPUT_NUMBER || typeEnum.isPii());
    }

    /**
     * 是否可作为公开查询的条件题：只支持答案为单个确定值的题型，颜色不能用于核对身份
     *
     * @param type 题型编码
     * @return 是否可作为条件题；题型未知时返回 false
     */
    public static boolean isQueryCondition(String type) {
        SurveyQuestionTypeEnum typeEnum = of(type);
        return typeEnum != null && typeEnum != INPUT_TEXTAREA && typeEnum != COLOR
                && (typeEnum.isText() || typeEnum == INPUT_NUMBER || typeEnum == DATE || typeEnum == RANDOM_NUMBER
                || typeEnum.isSingleChoice());
    }

}
