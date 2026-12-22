package cn.iocoder.yudao.module.iot.core.biz.dto;

import lombok.Data;

/**
 * IoT 产品信息 Response DTO
 *
 * @author 芋道源码
 */
@Data
public class IotProductRespDTO {

    /**
     * 产品编号
     */
    private Long id;
    /**
     * 租户编号
     */
    private Long tenantId;

}
