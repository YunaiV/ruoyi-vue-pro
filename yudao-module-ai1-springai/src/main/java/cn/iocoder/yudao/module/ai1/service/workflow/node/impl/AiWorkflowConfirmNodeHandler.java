package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.workflow.engine.AiWorkflowRunExecutor;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_RUN_CONFIRM_VALUE_INVALID;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「人工确认」节点处理器
 *
 * 执行到本节点前，执行器挂起运行（interruptBefore），并以 {@link #buildInputs} 的结果插入等待确认的节点运行；
 * 提交确认时按 {@link #validateValues} 校验表单值，以 {@link #buildOutputs} 的结果先写入节点运行的输出（恢复前进程中断时据此再恢复），
 * 恢复执行后本节点读取状态中的提交内容作为输出。
 *
 * 配置：message、fields [{name, label, type, required, options}]、timeoutHours；
 * 输入快照：{"message": 渲染后的提示, "fields": 表单字段, "timeoutHours": 超时小时数, "expireTime": 截止时间（毫秒时间戳，挂起时写入）}；
 * 输出：表单各字段的值，以及 {"confirmUserId": 确认人, "confirmTime": 确认时间（毫秒时间戳）}
 *
 * 不做：审批链、通知、待办、指定确认人；有 ai1:workflow:confirm 权限的用户都可以确认，第一个有效提交生效
 *
 * @author 芋道源码
 */
@Component
public class AiWorkflowConfirmNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 输入快照的字段：截止时间（毫秒时间戳），挂起时由执行器写入
     */
    public static final String INPUT_EXPIRE_TIME = "expireTime";
    /**
     * 文本字段的最大长度
     */
    private static final int TEXT_MAX_LENGTH = 10000;

    // TODO DONE @AI：“DEFAULT_TIMEOUT_HOURS”放到配置类里；（移到 yudao.ai1.workflow.confirm.timeout-hours）
    @Resource
    private YudaoAiProperties aiProperties;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.CONFIRM;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        int timeoutHours = ObjUtil.defaultIfNull(config.getInteger(CONFIG_TIMEOUT_HOURS),
                aiProperties.getWorkflow().getConfirm().getTimeoutHours());
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_MESSAGE, AiWorkflowGraphParser.render(config.getString(CONFIG_MESSAGE), context.getState()));
        inputs.put(CONFIG_FIELDS, getFields(config));
        inputs.put(CONFIG_TIMEOUT_HOURS, timeoutHours);
        inputs.put(INPUT_EXPIRE_TIME, System.currentTimeMillis() + TimeUnit.HOURS.toMillis(timeoutHours));
        return inputs;
    }

    @Override
    @SuppressWarnings("unchecked")
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 恢复执行时，执行器已校验提交内容对应本节点、本轮次；输出即提交确认时写入的 {@link #buildOutputs}
        Object value = context.getState().get(AiWorkflowRunGraph.STATE_CONFIRM_KEY);
        Object outputs = value instanceof Map ? ((Map<String, Object>) value).get(AiWorkflowRunExecutor.CONFIRM_OUTPUTS) : null;
        if (!(outputs instanceof Map)) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "没有确认提交");
        }
        return AiWorkflowNodeResult.of(new LinkedHashMap<>((Map<String, Object>) outputs));
    }

    /**
     * 构建确认节点的输出：表单各字段的值，以及确认人、确认时间
     *
     * @param values 校验后的表单值，见 {@link #validateValues}
     * @param userId 确认人
     * @return 输出
     */
    public static Map<String, Object> buildOutputs(Map<String, Object> values, Long userId) {
        Map<String, Object> outputs = new LinkedHashMap<>(values);
        outputs.put(OUTPUT_CONFIRM_USER_ID, userId);
        outputs.put(OUTPUT_CONFIRM_TIME, System.currentTimeMillis());
        return outputs;
    }

    /**
     * 校验并规整提交的表单值：只保留配置的字段；必填不能为空；文本不超过长度上限，数字、布尔转为对应类型，单选必须是选项之一
     *
     * @param config 确认节点的配置
     * @param values 提交的值，可为空
     * @return 规整后的值，key 为字段名；未填写的可选字段为 null
     */
    public static Map<String, Object> validateValues(JSONObject config, Map<String, Object> values) {
        Map<String, Object> source = MapUtil.emptyIfNull(values);
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map<String, Object> field : getFields(config)) {
            String name = (String) field.get(CONFIG_NAME);
            String label = StrUtil.blankToDefault((String) field.get(CONFIG_LABEL), name);
            Object value = source.get(name);
            // 1. 空值：必填时报错，否则为 null
            if (StrUtil.isBlankIfStr(value)) {
                if (Boolean.TRUE.equals(field.get(CONFIG_REQUIRED))) {
                    throw exception(WORKFLOW_RUN_CONFIRM_VALUE_INVALID, label + "不能为空");
                }
                result.put(name, null);
                continue;
            }
            // 2. 按类型规整
            result.put(name, convertValue((String) field.get(CONFIG_TYPE), label, value, field.get(CONFIG_OPTIONS)));
        }
        return result;
    }

    /**
     * 按字段类型规整一个非空的表单值：数字、布尔、单选、文本，不合法时抛出业务异常
     *
     * @param type    字段类型
     * @param label   字段名称，用于提示
     * @param value   提交的值
     * @param options 单选的可选值
     * @return 规整后的值
     */
    private static Object convertValue(String type, String label, Object value, Object options) {
        // 1. 数字
        if (CONFIRM_FIELD_TYPE_NUMBER.equals(type)) {
            BigDecimal number = AiWorkflowGraphParser.toNumber(value);
            if (number == null) {
                throw exception(WORKFLOW_RUN_CONFIRM_VALUE_INVALID, label + "必须是数字");
            }
            return number;
        }
        // 2. 布尔
        if (CONFIRM_FIELD_TYPE_BOOLEAN.equals(type)) {
            if (value instanceof Boolean) {
                return value;
            }
            if ("true".equals(value) || "false".equals(value)) {
                return Boolean.valueOf((String) value);
            }
            throw exception(WORKFLOW_RUN_CONFIRM_VALUE_INVALID, label + "必须是布尔值");
        }
        // 3. 单选
        if (CONFIRM_FIELD_TYPE_SELECT.equals(type)) {
            if (!(value instanceof String) || !(options instanceof List) || !((List<?>) options).contains(value)) {
                throw exception(WORKFLOW_RUN_CONFIRM_VALUE_INVALID, label + "不是可选的值");
            }
            return value;
        }
        // 4. 文本：text、textarea
        if (!(value instanceof String)) {
            throw exception(WORKFLOW_RUN_CONFIRM_VALUE_INVALID, label + "必须是文本");
        }
        if (((String) value).length() > TEXT_MAX_LENGTH) {
            throw exception(WORKFLOW_RUN_CONFIRM_VALUE_INVALID, label + "最长 " + TEXT_MAX_LENGTH + " 个字符");
        }
        return value;
    }

    /**
     * @param config 确认节点的配置
     * @return 表单字段，元素为 {name, label, type, required, options}；跳过格式不正确的
     */
    private static List<Map<String, Object>> getFields(JSONObject config) {
        List<Map<String, Object>> fields = new ArrayList<>();
        if (!(config.get(CONFIG_FIELDS) instanceof JSONArray)) {
            return fields;
        }
        for (Object item : (JSONArray) config.get(CONFIG_FIELDS)) {
            if (!(item instanceof JSONObject)) {
                continue;
            }
            JSONObject field = (JSONObject) item;
            if (StrUtil.isBlank(field.getString(CONFIG_NAME))) {
                continue;
            }
            Map<String, Object> copy = new LinkedHashMap<>();
            copy.put(CONFIG_NAME, field.getString(CONFIG_NAME));
            copy.put(CONFIG_LABEL, field.getString(CONFIG_LABEL));
            copy.put(CONFIG_TYPE, StrUtil.blankToDefault(field.getString(CONFIG_TYPE), CONFIRM_FIELD_TYPE_TEXT));
            copy.put(CONFIG_REQUIRED, Boolean.TRUE.equals(field.getBoolean(CONFIG_REQUIRED)));
            if (field.get(CONFIG_OPTIONS) instanceof JSONArray) {
                copy.put(CONFIG_OPTIONS, new ArrayList<>(field.getJSONArray(CONFIG_OPTIONS)));
            }
            fields.add(copy);
        }
        return fields;
    }

}
