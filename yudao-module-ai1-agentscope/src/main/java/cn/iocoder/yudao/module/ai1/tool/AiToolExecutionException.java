package cn.iocoder.yudao.module.ai1.tool;

/**
 * 工具执行异常：错误信息作为工具结果返回给模型，由模型自行修正后继续，不终止本条回复
 *
 * 入参校验不通过、业务预算超限等“模型可以改正”的错误使用本异常；其它未处理的异常视为工具故障，终止本条回复
 *
 * @author 芋道源码
 */
public class AiToolExecutionException extends RuntimeException {

    public AiToolExecutionException(String message) {
        super(message);
    }

    public AiToolExecutionException(String message, Throwable cause) {
        super(message, cause);
    }

}
