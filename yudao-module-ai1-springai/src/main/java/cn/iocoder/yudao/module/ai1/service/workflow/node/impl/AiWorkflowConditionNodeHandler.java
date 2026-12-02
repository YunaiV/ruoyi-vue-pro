package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;

// TODO @AI：或者 workflow 有个自己的 constants 类？
/**
 * AI 工作流「条件分支」节点处理器：按分支顺序求值，第一个命中的分支生效，都不命中走默认分支；分支内的条件按 AND / OR 短路求值
 *
 * 输出 {"branch": 命中的分支编号或 default}；路由由条件边按它选择唯一的下一个节点，见 {@link AiWorkflowRunGraph#getConditionHandle(Object)}
 *
 * 比较规则：
 * 1. EQ / NE：两边都是数字（或数字字符串）时按数值比较，否则按文本比较
 * 2. GT / GTE / LT / LTE：两边必须是数字，否则节点失败
 * 3. CONTAINS / NOT_CONTAINS：左值为数组时判断元素，否则按文本包含
 * 4. STARTS_WITH / ENDS_WITH：按文本
 * 5. EMPTY / NOT_EMPTY：null、空串、空数组、空对象为空
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowConditionNodeHandler implements AiWorkflowNodeHandler {

    @Override
    public String getType() {
        return AiWorkflowNodeTypeEnum.CONDITION.getType();
    }

    @Override
    public Map<String, Object> buildInput(AiWorkflowNodeContext context) {
        return null;
    }

    // TODO @AI：一些 key ，是不是在 parser 里面提供掉解析？不然这里单独解析，或者怎么样，不够通用哈？！
    // TODO @AI：方法内注释；
    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> input) {
        List<Map<String, Object>> caseResults = new ArrayList<>();
        String branch = AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT;
        for (Object caseItem : context.node().config().getJSONArray("cases")) {
            JSONObject caseObj = (JSONObject) caseItem;
            boolean or = "OR".equals(caseObj.getString("logic"));
            List<Map<String, Object>> conditionResults = new ArrayList<>();
            boolean matched = !or;
            for (Object conditionItem : caseObj.getJSONArray("conditions")) {
                JSONObject condition = (JSONObject) conditionItem;
                Object left = AiWorkflowGraphParser.evaluate(condition.getString("left"), context.state());
                Object right = condition.get("right") instanceof String rightText
                        ? AiWorkflowGraphParser.evaluate(rightText, context.state()) : null;
                String operator = condition.getString("operator");
                boolean result = compare(left, operator, right);
                Map<String, Object> conditionResult = new LinkedHashMap<>();
                conditionResult.put("left", left);
                conditionResult.put("operator", operator);
                conditionResult.put("right", right);
                conditionResult.put("result", result);
                conditionResults.add(conditionResult);
                matched = or ? matched || result : matched && result;
                // 短路：OR 已命中、AND 已不命中时，不再求值后续条件
                if (or == matched) {
                    break;
                }
            }
            Map<String, Object> caseResult = new LinkedHashMap<>();
            caseResult.put("id", caseObj.getString("id"));
            caseResult.put("logic", or ? "OR" : "AND");
            caseResult.put("matched", matched);
            caseResult.put("conditions", conditionResults);
            caseResults.add(caseResult);
            if (matched) {
                branch = caseObj.getString("id");
                break;
            }
        }

        Map<String, Object> resultInput = new LinkedHashMap<>();
        resultInput.put("cases", caseResults);
        Map<String, Object> output = new LinkedHashMap<>();
        output.put(AiWorkflowRunGraph.CONDITION_OUTPUT_BRANCH_KEY, branch);
        return new AiWorkflowNodeResult(resultInput, output);
    }

    // TODO @AI：一些 key ，是不是在 parser 里面提供掉解析？不然这里单独解析，或者怎么样，不够通用哈？！
    // TODO @AI：方法内注释；
    static boolean compare(Object left, String operator, Object right) {
        return switch (operator) {
            case "EQ" -> isEqual(left, right);
            case "NE" -> !isEqual(left, right);
            case "GT" -> compareNumber(left, operator, right) > 0;
            case "GTE" -> compareNumber(left, operator, right) >= 0;
            case "LT" -> compareNumber(left, operator, right) < 0;
            case "LTE" -> compareNumber(left, operator, right) <= 0;
            case "CONTAINS" -> contains(left, right);
            case "NOT_CONTAINS" -> !contains(left, right);
            case "STARTS_WITH" -> AiWorkflowGraphParser.formatValue(left).startsWith(AiWorkflowGraphParser.formatValue(right));
            case "ENDS_WITH" -> AiWorkflowGraphParser.formatValue(left).endsWith(AiWorkflowGraphParser.formatValue(right));
            case "EMPTY" -> isEmpty(left);
            case "NOT_EMPTY" -> !isEmpty(left);
            default -> throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "不支持的比较方式(" + operator + ")");
        };
    }

    // TODO @AI：方法注释；
    private static boolean isEqual(Object left, Object right) {
        BigDecimal leftNumber = toNumber(left);
        BigDecimal rightNumber = toNumber(right);
        if (leftNumber != null && rightNumber != null) {
            return leftNumber.compareTo(rightNumber) == 0;
        }
        return Objects.equals(AiWorkflowGraphParser.formatValue(left), AiWorkflowGraphParser.formatValue(right));
    }

    // TODO @AI：方法注释；
    private static int compareNumber(Object left, String operator, Object right) {
        BigDecimal leftNumber = toNumber(left);
        BigDecimal rightNumber = toNumber(right);
        if (leftNumber == null || rightNumber == null) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "比较方式(" + operator + ")要求两边都是数字，实际为("
                    + StrUtil.maxLength(AiWorkflowGraphParser.formatValue(left), 50) + ")、("
                    + StrUtil.maxLength(AiWorkflowGraphParser.formatValue(right), 50) + ")");
        }
        return leftNumber.compareTo(rightNumber);
    }

    // TODO @AI：方法注释；
    private static boolean contains(Object left, Object right) {
        String rightText = AiWorkflowGraphParser.formatValue(right);
        if (left instanceof Collection<?> collection) {
            return collection.stream().anyMatch(item -> AiWorkflowGraphParser.formatValue(item).equals(rightText));
        }
        return AiWorkflowGraphParser.formatValue(left).contains(rightText);
    }

    // TODO @AI：方法注释；
    // TODO @AI：貌似有不少这样的方法，感觉是不是 workflowutils 有个自己的？
    private static boolean isEmpty(Object value) {
        if (value == null) {
            return true;
        }
        if (value instanceof CharSequence text) {
            return text.isEmpty();
        }
        if (value instanceof Collection<?> collection) {
            return collection.isEmpty();
        }
        if (value instanceof JSONArray array) {
            return array.isEmpty();
        }
        return value instanceof Map<?, ?> map && map.isEmpty();
    }

    // TODO @AI：方法注释；
    // TODO @AI：貌似有不少这样的方法，感觉是不是 workflowutils 有个自己的？
    private static BigDecimal toNumber(Object value) {
        if (value instanceof Number number) {
            return new BigDecimal(number.toString());
        }
        if (value instanceof String text && NumberUtil.isNumber(text.trim())) {
            try {
                return new BigDecimal(text.trim());
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        return null;
    }

}
