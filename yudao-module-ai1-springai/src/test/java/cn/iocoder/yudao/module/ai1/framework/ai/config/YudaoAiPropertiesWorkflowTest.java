package cn.iocoder.yudao.module.ai1.framework.ai.config;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// TODO @AI：properties 不要搞单测；
/**
 * {@link YudaoAiProperties.Workflow} 的校验：默认 0 表示不限，负数、空值给出中文错误
 *
 * @author 芋道源码
 */
public class YudaoAiPropertiesWorkflowTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    public void testValidate_default() {
        YudaoAiProperties.Workflow workflow = new YudaoAiProperties.Workflow();

        assertEquals(0, workflow.getWorkerCount());
        assertEquals(0, workflow.getNodeThreadMax());
        assertEquals(0, workflow.getBranchConcurrency());
        assertEquals(Duration.ZERO, workflow.getRunTimeout());
        assertTrue(VALIDATOR.validate(workflow).isEmpty());
    }

    @Test
    public void testValidate_positive() {
        YudaoAiProperties.Workflow workflow = new YudaoAiProperties.Workflow();
        workflow.setWorkerCount(8);
        workflow.setNodeThreadMax(32);
        workflow.setBranchConcurrency(4);
        workflow.setRunTimeout(Duration.ofMinutes(10));

        assertTrue(VALIDATOR.validate(workflow).isEmpty());
    }

    @Test
    public void testValidate_negative() {
        YudaoAiProperties.Workflow workflow = new YudaoAiProperties.Workflow();
        workflow.setWorkerCount(-1);
        workflow.setNodeThreadMax(-1);
        workflow.setBranchConcurrency(-1);
        workflow.setRunTimeout(Duration.ofSeconds(-1));

        assertEquals(Set.of("工作流运行并发数不能为负数，0 表示不限", "工作流节点线程数不能为负数，0 表示不限",
                "工作流并行分支并发数不能为负数，0 表示不限", "工作流运行最长时长不能为负数，0 表示不限"), messages(workflow));
    }

    @Test
    public void testValidate_null() {
        YudaoAiProperties.Workflow workflow = new YudaoAiProperties.Workflow();
        workflow.setWorkerCount(null);
        workflow.setNodeThreadMax(null);
        workflow.setBranchConcurrency(null);
        workflow.setRunTimeout(null);

        assertEquals(Set.of("工作流运行并发数不能为空", "工作流节点线程数不能为空", "工作流并行分支并发数不能为空",
                "工作流运行最长时长不能为空"), messages(workflow));
    }

    private static Set<String> messages(YudaoAiProperties.Workflow workflow) {
        return VALIDATOR.validate(workflow).stream().map(ConstraintViolation::getMessage).collect(Collectors.toSet());
    }

}
