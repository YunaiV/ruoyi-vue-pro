package cn.iocoder.yudao.module.survey.framework.engine.core.logic;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyCellTypeEnum;
import cn.iocoder.yudao.module.survey.enums.survey.SurveyQuestionTypeEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyAxis;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveyQuestion;
import cn.iocoder.yudao.module.survey.framework.engine.core.schema.SurveySchema;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyNumberRule;
import cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveySchemaUtils;
import lombok.Data;
import lombok.experimental.UtilityClass;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static cn.iocoder.yudao.module.survey.framework.engine.core.util.SurveyValueUtils.*;

/**
 * 公式引擎，全程十进制计算
 *
 * @author 芋道源码
 */
@UtilityClass
public class SurveyFormulaEngine {

    /**
     * 公式结果默认保留的小数位数
     */
    public static final int DEFAULT_PRECISION = 2;
    /**
     * 除法保留的小数位
     */
    private static final int DIVIDE_SCALE = 10;
    /**
     * 引用语法：{题.行或项.列}，题目 Key 之后最多两级
     */
    private static final String REFERENCE_REGEX = "\\{([a-zA-Z][a-zA-Z0-9_]{0,31}(?:\\.[a-zA-Z][a-zA-Z0-9_]{0,31}){0,2})}";
    /**
     * 引用语法的匹配模式
     */
    private static final Pattern REFERENCE_PATTERN = Pattern.compile(REFERENCE_REGEX);

    /**
     * 支持的函数名
     */
    private static final List<String> FUNCTIONS = Arrays.asList("SUM", "AVG", "MIN", "MAX", "ROUND");

    /**
     * 词法单元：数字、引用、函数名、运算符与括号，允许前置空白
     */
    private static final Pattern TOKEN_PATTERN = Pattern.compile(
            "[ \\t\\r\\n]*(?:(\\d{1,20}(?:\\.\\d{1,10})?)|" + REFERENCE_REGEX + "|([A-Z]+)|([-+*/(),]))");
    /**
     * 公式的最大字符数
     */
    private static final int MAX_LENGTH = 1000;
    /**
     * 嵌套上限，防止恶意公式撑爆调用栈
     */
    private static final int MAX_DEPTH = 50;

    /**
     * 计算公式
     *
     * @param expression 公式
     * @param precision 结果小数位数，0 至 4
     * @param schema 问卷内容
     * @param answers 可见题的答案，隐藏题不应传入
     * @return 结果；语法错误、除零、引用全部未答或超出可存范围时返回 null
     */
    public static BigDecimal evaluate(String expression, Integer precision, SurveySchema schema, Map<String, Object> answers) {
        return evaluate(expression, precision != null ? precision : DEFAULT_PRECISION,
                SurveySchemaUtils.getQuestionMap(schema), answers);
    }

    /**
     * 计算公式；语法错误、除零、引用全部未答或超出可存范围时返回空
     */
    static BigDecimal evaluate(String expression, int precision, Map<String, SurveyQuestion> questionMap,
                               Map<String, Object> answers) {
        Node root;
        try {
            root = Parser.parse(expression);
        } catch (IllegalArgumentException ignored) {
            // 发布体检会拦截语法错误，这里按空结果处理，不影响其他题
            return null;
        }
        List<Reference> references = new ArrayList<>();
        collectReferences(root, false, references);
        if (!references.isEmpty() && references.stream()
                .allMatch(reference -> getValues(reference, questionMap, answers).isEmpty())) {
            return null;
        }
        BigDecimal value = evaluateNode(root, questionMap, answers);
        if (value == null) {
            return null;
        }
        value = value.setScale(Math.max(0, Math.min(SurveyNumberRule.MAX_SCALE, precision)), RoundingMode.HALF_UP);
        return isStorable(value) ? toCanonicalDecimal(value) : null;
    }

    /**
     * 校验公式语法
     *
     * @param expression 公式
     * @return 错误原因，合法时返回 null
     */
    public static String validateSyntax(String expression) {
        try {
            Parser.parse(expression);
            return null;
        } catch (IllegalArgumentException e) {
            return e.getMessage();
        }
    }

    /**
     * 提取公式中的引用；语法错误时仍按引用写法提取，此时不区分是否在聚合函数内
     *
     * @param expression 公式
     * @return 引用列表，按出现顺序，不去重
     */
    public static List<Reference> parseReferences(String expression) {
        List<Reference> references = new ArrayList<>();
        try {
            collectReferences(Parser.parse(expression), false, references);
        } catch (IllegalArgumentException ignored) {
            references.clear();
            Matcher matcher = REFERENCE_PATTERN.matcher(StrUtil.nullToEmpty(expression));
            while (matcher.find()) {
                references.add(newReference(matcher.group(1), false));
            }
        }
        return references;
    }

    /**
     * 引用是否为只能放在聚合函数内的列
     */
    public static boolean isListReference(SurveyQuestion question) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        return type == SurveyQuestionTypeEnum.MATRIX_AUTO || type == SurveyQuestionTypeEnum.SUBFORM;
    }

    /**
     * 引用能否取到数值：题型支持、层级正确，且行、列、填空项存在并为数值类型
     */
    public static boolean isNumberReference(SurveyQuestion question, List<String> subKeys) {
        SurveyQuestionTypeEnum type = SurveyQuestionTypeEnum.of(question.getType());
        if (type == null) {
            return false;
        }
        if (type.isNumber() || type == SurveyQuestionTypeEnum.FORMULA) {
            return subKeys.isEmpty();
        }
        if (type == SurveyQuestionTypeEnum.MATRIX_NUMBER || type == SurveyQuestionTypeEnum.MATRIX_MIXED) {
            return subKeys.size() == 2 && findAxis(question.getRows(), subKeys.get(0)) != null
                    && isNumberAxis(question, findAxis(question.getCols(), subKeys.get(1)));
        }
        if (subKeys.size() != 1) {
            return false;
        }
        String subKey = subKeys.get(0);
        switch (type) {
            case MATRIX_SCALE:
            case MATRIX_RATE:
            case MATRIX_SLIDER:
                return findAxis(question.getRows(), subKey) != null;
            case PROPORTION:
                return findOption(question.getOptions(), subKey) != null;
            case MULTI_BLANK:
            case HORZ_BLANK:
                return isNumberAxis(question, findAxis(question.getBlanks(), subKey));
            case MATRIX_AUTO:
                return isNumberAxis(question, findAxis(question.getCols(), subKey));
            case SUBFORM:
                SurveyQuestion child = findQuestion(question.getChildren(), subKey);
                return child != null && SurveyQuestionTypeEnum.INPUT_NUMBER.getType().equals(child.getType());
            default:
                return false;
        }
    }

    /**
     * 判断矩阵列是否为数字列
     */
    private static boolean isNumberAxis(SurveyQuestion question, SurveyAxis axis) {
        return axis != null && getCellType(question, axis) == SurveyCellTypeEnum.NUMBER;
    }

    /**
     * 收集表达式引用的题目，并标记是否在聚合函数内
     */
    private static void collectReferences(Node node, boolean aggregated, List<Reference> references) {
        if (node.type == NodeType.REFERENCE) {
            references.add(newReference(node.text, aggregated));
            return;
        }
        boolean aggregate = node.type == NodeType.FUNCTION && !"ROUND".equals(node.text);
        if (node.args != null) {
            node.args.forEach(arg -> collectReferences(arg, aggregate, references));
        }
    }

    /**
     * 解析「题目.行.列」格式的引用
     */
    private static Reference newReference(String text, boolean aggregated) {
        List<String> keys = Arrays.asList(text.split("\\."));
        return new Reference().setQuestionKey(keys.get(0))
                .setSubKeys(new ArrayList<>(keys.subList(1, keys.size()))).setAggregated(aggregated);
    }

    /**
     * 取引用的数值，未答返回空列表；自增矩阵、子表单的列返回各行的值
     */
    private static List<BigDecimal> getValues(Reference reference, Map<String, SurveyQuestion> questionMap,
                                              Map<String, Object> answers) {
        SurveyQuestion question = questionMap.get(reference.getQuestionKey());
        Object answer = answers.get(reference.getQuestionKey());
        if (question == null || answer == null || !isNumberReference(question, reference.getSubKeys())) {
            return Collections.emptyList();
        }
        List<Object> items = isListReference(question) ? asList(answer) : Collections.singletonList(answer);
        List<BigDecimal> values = new ArrayList<>();
        for (Object item : items) {
            Object value = item;
            for (String subKey : reference.getSubKeys()) {
                value = asMap(value).get(subKey);
            }
            BigDecimal number = getScoreValue(value);
            if (number != null) {
                values.add(number);
            }
        }
        return values;
    }

    /**
     * 计算节点，任一操作数为空则结果为空
     */
    private static BigDecimal evaluateNode(Node node, Map<String, SurveyQuestion> questionMap, Map<String, Object> answers) {
        switch (node.type) {
            case NUMBER:
                return new BigDecimal(node.text);
            case REFERENCE:
                Reference reference = newReference(node.text, false);
                SurveyQuestion question = questionMap.get(reference.getQuestionKey());
                if (question != null && isListReference(question)) {
                    return null;
                }
                List<BigDecimal> values = getValues(reference, questionMap, answers);
                return values.isEmpty() ? BigDecimal.ZERO : values.get(0);
            case NEGATE:
                BigDecimal operand = evaluateNode(node.args.get(0), questionMap, answers);
                return operand != null ? operand.negate() : null;
            case BINARY:
                return calculate(node.text, evaluateNode(node.args.get(0), questionMap, answers),
                        evaluateNode(node.args.get(1), questionMap, answers));
            default:
                return evaluateFunction(node, questionMap, answers);
        }
    }

    /**
     * 计算二元运算，任一操作数为空或除数为 0 时返回空
     */
    private static BigDecimal calculate(String operator, BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return null;
        }
        switch (operator) {
            case "+":
                return left.add(right);
            case "-":
                return left.subtract(right);
            case "*":
                return left.multiply(right);
            default:
                return right.signum() == 0 ? null : left.divide(right, DIVIDE_SCALE, RoundingMode.HALF_UP);
        }
    }

    /**
     * 计算函数调用
     */
    private static BigDecimal evaluateFunction(Node node, Map<String, SurveyQuestion> questionMap, Map<String, Object> answers) {
        if ("ROUND".equals(node.text)) {
            BigDecimal value = evaluateNode(node.args.get(0), questionMap, answers);
            int scale = node.args.size() > 1 ? Integer.parseInt(node.args.get(1).text) : 0;
            return value != null ? value.setScale(scale, RoundingMode.HALF_UP) : null;
        }
        // 1. 直接引用的参数未答时跳过，算式参数按普通算术求值
        List<BigDecimal> values = new ArrayList<>();
        for (Node arg : node.args) {
            if (arg.type == NodeType.REFERENCE) {
                values.addAll(getValues(newReference(arg.text, true), questionMap, answers));
                continue;
            }
            BigDecimal value = evaluateNode(arg, questionMap, answers);
            if (value == null) {
                return null;
            }
            values.add(value);
        }
        // 2. 聚合
        if ("SUM".equals(node.text)) {
            return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        }
        if (values.isEmpty()) {
            return null;
        }
        switch (node.text) {
            case "MIN":
                return Collections.min(values);
            case "MAX":
                return Collections.max(values);
            default:
                return values.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(values.size()), DIVIDE_SCALE, RoundingMode.HALF_UP);
        }
    }

    /**
     * 公式中的题目引用
     *
     * @author 芋道源码
     */
    @Data
    public static class Reference {

        /**
         * 题目 Key
         */
        private String questionKey;
        /**
         * 行、列、填空项、选项或子题 Key，最多两级
         */
        private List<String> subKeys;
        /**
         * 是否直接作为聚合函数的参数
         */
        private Boolean aggregated;

    }

    /**
     * 语法节点类型
     *
     * @author 芋道源码
     */
    private enum NodeType { NUMBER, REFERENCE, NEGATE, BINARY, FUNCTION }

    /**
     * 语法节点
     *
     * @author 芋道源码
     */
    private static class Node {

        /**
         * 节点类型
         */
        final NodeType type;
        /**
         * 数字文本、引用、运算符或函数名
         */
        final String text;
        /**
         * 子节点：运算数或函数参数；没有时为空
         */
        final List<Node> args;

        Node(NodeType type, String text, List<Node> args) {
            this.type = type;
            this.text = text;
            this.args = args;
        }

    }

    /**
     * 公式解析器，递归下降，只认四则运算、括号、5 个函数与题目引用
     *
     * @author 芋道源码
     */
    private static class Parser {

        /**
         * 公式拆分后的词法单元
         */
        private final List<Node> tokens = new ArrayList<>();
        /**
         * 当前读取到的词法单元下标
         */
        private int position;
        /**
         * 当前嵌套深度
         */
        private int depth;

        private Parser(String expression) {
            String text = StrUtil.nullToEmpty(expression).replaceAll("[ \\t\\r\\n]+\\z", "");
            if (text.isEmpty()) {
                throw new IllegalArgumentException("公式不能为空");
            }
            if (text.length() > MAX_LENGTH) {
                throw new IllegalArgumentException("公式不能超过 " + MAX_LENGTH + " 个字符");
            }
            Matcher matcher = TOKEN_PATTERN.matcher(text);
            int index = 0;
            while (index < text.length()) {
                matcher.region(index, text.length());
                if (!matcher.lookingAt()) {
                    throw new IllegalArgumentException("第 " + (index + 1) + " 个字符附近无法识别");
                }
                if (matcher.group(1) != null) {
                    tokens.add(new Node(NodeType.NUMBER, matcher.group(1), null));
                } else if (matcher.group(2) != null) {
                    tokens.add(new Node(NodeType.REFERENCE, matcher.group(2), null));
                } else if (matcher.group(3) != null) {
                    if (!FUNCTIONS.contains(matcher.group(3))) {
                        throw new IllegalArgumentException("不支持函数 " + matcher.group(3));
                    }
                    tokens.add(new Node(NodeType.FUNCTION, matcher.group(3), null));
                } else {
                    tokens.add(new Node(NodeType.BINARY, matcher.group(4), null));
                }
                index = matcher.end();
            }
        }

        /**
         * 解析公式
         *
         * @param expression 公式
         * @return 语法树
         * @throws IllegalArgumentException 语法错误，消息为可展示的原因
         */
        static Node parse(String expression) {
            Parser parser = new Parser(expression);
            Node node = parser.parseExpression();
            if (parser.position < parser.tokens.size()) {
                throw new IllegalArgumentException("「" + parser.peek() + "」位置不正确");
            }
            return node;
        }

        /**
         * 解析加减表达式，并限制嵌套深度
         */
        private Node parseExpression() {
            if (++depth > MAX_DEPTH) {
                throw new IllegalArgumentException("括号嵌套过深");
            }
            Node left = parseTerm();
            while ("+".equals(peekSymbol()) || "-".equals(peekSymbol())) {
                String operator = next().text;
                left = new Node(NodeType.BINARY, operator, Arrays.asList(left, parseTerm()));
            }
            depth--;
            return left;
        }

        /**
         * 解析乘除表达式
         */
        private Node parseTerm() {
            Node left = parseFactor();
            while ("*".equals(peekSymbol()) || "/".equals(peekSymbol())) {
                String operator = next().text;
                left = new Node(NodeType.BINARY, operator, Arrays.asList(left, parseFactor()));
            }
            return left;
        }

        /**
         * 解析带负号的因子
         */
        private Node parseFactor() {
            boolean negative = false;
            while ("-".equals(peekSymbol())) {
                next();
                negative = !negative;
            }
            Node node = parsePrimary();
            return negative ? new Node(NodeType.NEGATE, "-", Collections.singletonList(node)) : node;
        }

        /**
         * 解析数字、引用、函数或括号
         */
        private Node parsePrimary() {
            Node token = next();
            if (token.type == NodeType.NUMBER || token.type == NodeType.REFERENCE) {
                return token;
            }
            if (token.type == NodeType.FUNCTION) {
                return parseFunction(token.text);
            }
            if ("(".equals(token.text)) {
                Node node = parseExpression();
                expect(")");
                return node;
            }
            throw new IllegalArgumentException("「" + token.text + "」位置不正确");
        }

        /**
         * 解析函数的参数列表
         */
        private Node parseFunction(String name) {
            expect("(");
            List<Node> args = new ArrayList<>();
            args.add(parseExpression());
            while (",".equals(peekSymbol())) {
                next();
                args.add(parseExpression());
            }
            expect(")");
            if ("ROUND".equals(name) && (args.size() > 2
                    || (args.size() == 2 && !(args.get(1).type == NodeType.NUMBER && args.get(1).text.matches("[0-4]"))))) {
                throw new IllegalArgumentException("ROUND 的小数位数须为 0 到 4 的整数");
            }
            return new Node(NodeType.FUNCTION, name, args);
        }

        /**
         * 读取指定符号，不匹配时抛出异常
         */
        private void expect(String symbol) {
            if (!symbol.equals(peekSymbol())) {
                throw new IllegalArgumentException("缺少「" + symbol + "」");
            }
            next();
        }

        /**
         * 读取下一个标记，没有剩余标记时抛出异常
         */
        private Node next() {
            if (position >= tokens.size()) {
                throw new IllegalArgumentException("公式不完整");
            }
            return tokens.get(position++);
        }

        /**
         * 查看下一个标记的文本，不移动位置
         */
        private String peek() {
            return position < tokens.size() ? tokens.get(position).text : null;
        }

        /**
         * 查看下一个符号，不是符号时返回空
         */
        private String peekSymbol() {
            return position < tokens.size() && tokens.get(position).type == NodeType.BINARY ? peek() : null;
        }

    }

}
