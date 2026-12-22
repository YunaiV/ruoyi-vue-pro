package cn.iocoder.yudao.module.mes.dal.dataobject.wm.transfer;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransferStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmTransferTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import cn.iocoder.yudao.module.mes.enums.DictTypeConstants;

/**
 * MES 转移单 DO
 *
 * @author 芋道源码
 */
@TableName("mes_wm_transfer")
@KeySequence("mes_wm_transfer_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesWmTransferDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 转移单编号
     */
    private String code;
    /**
     * 转移单名称
     */
    private String name;
    /**
     * 转移单类型
     *
     * 字典 {@link DictTypeConstants#MES_WM_TRANSFER_TYPE}
     * 枚举 {@link MesWmTransferTypeEnum}
     */
    private Integer type;

    /**
     * 是否配送
     */
    private Boolean deliveryFlag;
    /**
     * 收货人
     */
    private String recipientName;
    /**
     * 联系方式
     */
    private String recipientTelephone;
    /**
     * 目的地
     */
    private String destinationAddress;
    /**
     * 承运商
     */
    private String carrier;
    /**
     * 运输单号
     */
    private String shippingNumber;
    /**
     * 是否已确认
     */
    private Boolean confirmFlag;

    /**
     * 转移日期
     */
    private LocalDateTime transferDate;

    /**
     * 状态
     *
     * 字典 {@link DictTypeConstants#MES_WM_TRANSFER_STATUS}
     * 枚举 {@link MesWmTransferStatusEnum}
     */
    private Integer status;

    /**
     * 备注
     */
    private String remark;

}
