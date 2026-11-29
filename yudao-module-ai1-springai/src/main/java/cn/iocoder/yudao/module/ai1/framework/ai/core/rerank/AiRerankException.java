package cn.iocoder.yudao.module.ai1.framework.ai.core.rerank;

/**
 * 重排调用异常
 *
 * 消息已脱敏：不含密钥、请求地址和响应体，可以直接展示给用户；不挂原始异常（cause），细节见日志
 *
 * @author 芋道源码
 */
public class AiRerankException extends RuntimeException {

    public AiRerankException(String message) {
        super(message);
    }

}
