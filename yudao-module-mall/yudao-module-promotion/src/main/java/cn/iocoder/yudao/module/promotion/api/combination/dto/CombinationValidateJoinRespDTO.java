package cn.iocoder.yudao.module.promotion.api.combination.dto;

import lombok.Data;

/**
 * 校验参与拼团 Response DTO
 *
 * @author HUIHUI
 */
@Data
public class CombinationValidateJoinRespDTO {

    /**
     * 拼团活动编号
     */
    private Long activityId;
    /**
     * 拼团活动名称
     */
    private String name;

    /**
     * 拼团金额，单位：分
     */
    private Integer combinationPrice;

}
