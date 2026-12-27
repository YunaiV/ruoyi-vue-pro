package cn.iocoder.yudao.module.tms.dal.dataobject.order.agreement;

import cn.iocoder.yudao.framework.tenant.core.db.TenantBaseDO;
import cn.iocoder.yudao.module.tms.enums.DictTypeConstants;
import cn.iocoder.yudao.module.tms.enums.md.TmsVehicleTypeEnum;
import cn.iocoder.yudao.module.tms.enums.order.TmsPriceTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

/**
 * TMS 价格协议明细 DO
 *
 * @author 芋道源码
 */
@TableName("tms_price_agreement_item")
@KeySequence("tms_price_agreement_item_seq")
@Data
public class TmsPriceAgreementItemDO extends TenantBaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 价格协议编号
     *
     * 关联 {@link TmsPriceAgreementDO#getId()}
     */
    private Long agreementId;
    /**
     * 排序
     */
    private Integer sort;
    /**
     * 始发地区编号
     */
    private Integer startAreaId;
    /**
     * 目的地区编号
     */
    private Integer endAreaId;
    /**
     * 货物类型
     *
     * 字典 {@link DictTypeConstants#GOODS_TYPE}
     */
    private Integer goodsType;
    /**
     * 车型
     *
     * 枚举 {@link TmsVehicleTypeEnum}
     */
    private Integer vehicleType;
    /**
     * 计价方式
     *
     * 枚举 {@link TmsPriceTypeEnum}
     */
    private Integer priceType;
    /**
     * 阶梯下限
     */
    private BigDecimal measureMin;
    /**
     * 阶梯上限
     */
    private BigDecimal measureMax;
    /**
     * 单价，单位：分
     */
    private Long unitPrice;
    /**
     * 最低收费，单位：分
     */
    private Long minPrice;

}
