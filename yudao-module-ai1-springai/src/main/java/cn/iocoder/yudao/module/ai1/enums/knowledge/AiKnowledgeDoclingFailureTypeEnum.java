package cn.iocoder.yudao.module.ai1.enums.knowledge;

import cn.iocoder.yudao.framework.common.core.ArrayValuable;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.Arrays;

/**
 * AI 知识库 Docling 服务失败类别的枚举
 *
 * @author 芋道源码
 */
@AllArgsConstructor
@Getter
public enum AiKnowledgeDoclingFailureTypeEnum implements ArrayValuable<String> {

    DISABLED("DISABLED", "未启用"),
    CONNECT("CONNECT", "连接失败"),
    TIMEOUT("TIMEOUT", "超时"),
    UNAUTHORIZED("UNAUTHORIZED", "鉴权失败"),
    NOT_READY("NOT_READY", "未就绪"),
    SERVER_ERROR("SERVER_ERROR", "服务错误"),
    TASK_FAILED("TASK_FAILED", "解析任务失败");

    public static final String[] ARRAYS = Arrays.stream(values()).map(AiKnowledgeDoclingFailureTypeEnum::getValue).toArray(String[]::new);

    /**
     * 值
     */
    private final String value;
    /**
     * 名字
     */
    private final String name;

    @Override
    public String[] array() {
        return ARRAYS;
    }

}
