package cn.iocoder.yudao.module.mes.dal.dataobject.wm.packages;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * MES 装箱明细 DO
 *
 * @author 芋道源码
 */
@TableName("mes_wm_package_line")
@KeySequence("mes_wm_package_line_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesWmPackageLineDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 装箱单 ID
     *
     * 关联 {@link MesWmPackageDO#getId()}
     */
    private Long packageId;
    /**
     * 库存记录 ID
     */
    private Long materialStockId;
    /**
     * 产品物料 ID
     *
     * 关联 {@link MesMdItemDO#getId()}
     */
    private Long itemId;
    /**
     * 装箱数量
     */
    private BigDecimal quantity;
    /**
     * 生产工单 ID
     *
     * 关联 {@link MesProWorkOrderDO#getId()}
     */
    private Long workOrderId;
    /**
     * 有效期
     */
    private LocalDateTime expireDate;
    /**
     * 备注
     */
    private String remark;

}
