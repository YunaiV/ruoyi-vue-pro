package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowConditionOperatorEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「条件分支」节点处理器：按分支顺序求值，第一个命中的分支生效，都不命中走默认分支；分支内的条件按 AND / OR 短路求值
 *
 * 配置：cases [{id, logic, conditions [{left, operator, right}]}]，比较方式见 {@link AiWorkflowConditionOperatorEnum}；
 * 输入快照：逐条求值结果 {"cases": [{id, logic, matched, conditions [{left, operator, right, result}]}]}；
 * 输出 {"branch": 命中的分支编号或 default}；路由由条件边按它选择唯一的下一个节点，见 {@link AiWorkflowRunGraph#getConditionHandle(Object)}
 *
 * 比较规则（取值的类型转换见 AiWorkflowGraphParser 的 formatValue、toNumber）：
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
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.CONDITION;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        // 输入快照是逐条求值的结果，执行后由 AiWorkflowNodeResult.inputs 补充
        return null;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 配置已由完整校验保证：cases、conditions 为非空的对象数组，operator 受支持
        List<Map<String, Object>> caseResults = new ArrayList<>();
        String branch = AiWorkflowRunGraph.CONDITION_HANDLE_DEFAULT;
        for (Object caseItem : context.getNode().getConfig().getJSONArray(CONFIG_CASES)) {
            // 1. 按分支顺序求值，记录每个分支的结果
            JSONObject caseObj = (JSONObject) caseItem;
            boolean or = CONDITION_LOGIC_OR.equals(caseObj.getString(CONFIG_CASE_LOGIC));
            List<Map<String, Object>> conditionResults = new ArrayList<>();
            boolean matched = !or;
            for (Object conditionItem : caseObj.getJSONArray(CONFIG_CASE_CONDITIONS)) {
                // 1.1 计算左值、右值（整串只是一个引用时保留原始类型），比较
                JSONObject condition = (JSONObject) conditionItem;
                Object left = evaluate(condition.getString(CONFIG_CONDITION_LEFT), context.getState());
                Object right = condition.get(CONFIG_CONDITION_RIGHT) instanceof String
                        ? evaluate(((String) condition.get(CONFIG_CONDITION_RIGHT)), context.getState()) : null;
                String operator = condition.getString(CONFIG_CONDITION_OPERATOR);
                boolean result = compare(left, operator, right);
                Map<String, Object> conditionResult = new LinkedHashMap<>();
                conditionResult.put(CONFIG_CONDITION_LEFT, left);
                conditionResult.put(CONFIG_CONDITION_OPERATOR, operator);
                conditionResult.put(CONFIG_CONDITION_RIGHT, right);
                conditionResult.put("result", result);
                conditionResults.add(conditionResult);
                // 1.2 合并：短路，OR 已命中、AND 已不命中时，不再求值后续条件
                matched = or ? matched || result : matched && result;
                if (or == matched) {
                    break;
                }
            }
            Map<String, Object> caseResult = new LinkedHashMap<>();
            caseResult.put(CONFIG_CASE_ID, caseObj.getString(CONFIG_CASE_ID));
            caseResult.put(CONFIG_CASE_LOGIC, or ? CONDITION_LOGIC_OR : CONDITION_LOGIC_AND);
            caseResult.put("matched", matched);
            caseResult.put(CONFIG_CASE_CONDITIONS, conditionResults);
            caseResults.add(caseResult);
            // 2. 第一个命中的分支生效，不再求值后续分支
            if (matched) {
                branch = caseObj.getString(CONFIG_CASE_ID);
                break;
            }
        }

        // 3. 输入快照为逐条求值结果，输出为命中的分支
        Map<String, Object> resultInputs = new LinkedHashMap<>();
        resultInputs.put(CONFIG_CASES, caseResults);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(AiWorkflowRunGraph.CONDITION_OUTPUT_BRANCH_KEY, branch);
        return new AiWorkflowNodeResult(resultInputs, outputs);
    }

    /**
     * 按比较方式比较左值、右值
     *
     * @param left     左值
     * @param operator 比较方式，见 {@link AiWorkflowConditionOperatorEnum}
     * @param right    右值；只比较左值的比较方式忽略
     * @return 是否成立
     */
    static boolean compare(Object left, String operator, Object right) {
        // 完整校验已拒绝不受支持的比较方式，这里兜底按节点失败处理
        AiWorkflowConditionOperatorEnum operatorEnum = AiWorkflowConditionOperatorEnum.valueOfOperator(operator);
        if (operatorEnum == null) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "不支持的比较方式(" + operator + ")");
        }
        switch (operatorEnum) {
            case EQ:
                return isEqual(left, right);
            case NE:
                return !isEqual(left, right);
            case GT:
                return compareNumber(left, operator, right) > 0;
            case GTE:
                return compareNumber(left, operator, right) >= 0;
            case LT:
                return compareNumber(left, operator, right) < 0;
            case LTE:
                return compareNumber(left, operator, right) <= 0;
            case CONTAINS:
                return contains(left, right);
            case NOT_CONTAINS:
                return !contains(left, right);
            case STARTS_WITH:
                return formatValue(left).startsWith(formatValue(right));
            case ENDS_WITH:
                return formatValue(left).endsWith(formatValue(right));
            case EMPTY:
                return ObjUtil.isEmpty(left);
            case NOT_EMPTY:
                return ObjUtil.isNotEmpty(left);
            default:
                throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "不支持的比较方式(" + operator + ")");
        }
    }

    /**
     * 是否相等：两边都是数字时按数值比较（1 与 1.0 相等），否则按文本比较
     */
    private static boolean isEqual(Object left, Object right) {
        BigDecimal leftNumber = toNumber(left);
        BigDecimal rightNumber = toNumber(right);
        if (leftNumber != null && rightNumber != null) {
            return leftNumber.compareTo(rightNumber) == 0;
        }
        return ObjUtil.equals(formatValue(left), formatValue(right));
    }

    /**
     * 按数值比较，任一边不是数字时节点失败
     *
     * @return 左值与右值的比较结果，同 {@link BigDecimal#compareTo(BigDecimal)}
     */
    private static int compareNumber(Object left, String operator, Object right) {
        BigDecimal leftNumber = toNumber(left);
        BigDecimal rightNumber = toNumber(right);
        if (leftNumber == null || rightNumber == null) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "比较方式(" + operator + ")要求两边都是数字，实际为("
                    + StrUtil.maxLength(formatValue(left), 50) + ")、("
                    + StrUtil.maxLength(formatValue(right), 50) + ")");
        }
        return leftNumber.compareTo(rightNumber);
    }

    /**
     * 是否包含：左值为数组时判断是否有元素的文本等于右值，否则按文本包含
     */
    private static boolean contains(Object left, Object right) {
        String rightText = formatValue(right);
        if (left instanceof Collection<?>) {
            Collection<?> collection = (Collection<?>) left;
            return collection.stream().anyMatch(item -> formatValue(item).equals(rightText));
        }
        return formatValue(left).contains(rightText);
    }

}
