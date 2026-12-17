package cn.iocoder.yudao.module.pay.framework.pay.core.client.exception;

import lombok.Data;

/**
 * 支付系统异常 Exception
 */
@Data
public class PayClientException extends RuntimeException {

    public PayClientException(Throwable cause) {
        super(cause);
    }

}
