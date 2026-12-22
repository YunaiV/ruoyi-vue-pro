package cn.iocoder.yudao.module.mes.dal.dataobject.wm.stocktaking.task;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseAreaDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.warehouse.MesWmWarehouseLocationDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * MES 盘点结果 DO
 *
 * @author 芋道源码
 */
@TableName("mes_wm_stock_taking_task_result")
@KeySequence("mes_wm_stock_taking_task_result_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesWmStockTakingTaskResultDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 盘点任务编号
     *
     * 关联 {@link MesWmStockTakingTaskDO#getId()}
     */
    private Long taskId;
    /**
     * 盘点任务行编号
     *
     * 关联 {@link MesWmStockTakingTaskLineDO#getId()}
     */
    private Long lineId;

    /**
     * 库存编号
     */
    private Long materialStockId;
    /**
     * 物料编号
     *
     * 关联 {@link MesMdItemDO#getId()}
     */
    private Long itemId;

    /**
     * 批次编号
     */
    private Long batchId;
    /**
     * 批次编码
     */
    private String batchCode;

    /**
     * 仓库编号
     *
     * 关联 {@link MesWmWarehouseDO#getId()}
     */
    private Long warehouseId;
    /**
     * 库位编号
     *
     * 关联 {@link MesWmWarehouseLocationDO#getId()}
     */
    private Long locationId;
    /**
     * 库区编号
     *
     * 关联 {@link MesWmWarehouseAreaDO#getId()}
     */
    private Long areaId;

    /**
     * 在库数量
     */
    private BigDecimal quantity;
    /**
     * 盘点数量
     */
    private BigDecimal takingQuantity;

    /**
     * 备注
     */
    private String remark;

}
