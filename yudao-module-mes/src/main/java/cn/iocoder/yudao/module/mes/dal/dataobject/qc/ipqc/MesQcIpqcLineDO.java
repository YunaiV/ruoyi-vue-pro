package cn.iocoder.yudao.module.mes.dal.dataobject.qc.ipqc;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.unitmeasure.MesMdUnitMeasureDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.qc.indicator.MesQcIndicatorDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * MES 过程检验单行 DO
 *
 * @author 芋道源码
 */
@TableName("mes_qc_ipqc_line")
@KeySequence("mes_qc_ipqc_line_seq")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MesQcIpqcLineDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 过程检验单 ID
     *
     * 关联 {@link MesQcIpqcDO#getId()}
     */
    private Long ipqcId;
    /**
     * 检测指标 ID
     *
     * 关联 {@link MesQcIndicatorDO#getId()}
     */
    private Long indicatorId;
    /**
     * 检测工具
     *
     * 冗余 {@link MesQcIndicatorDO#getTool()}
     */
    private String tool;
    /**
     * 检测方法
     */
    private String checkMethod;
    /**
     * 标准值
     */
    private BigDecimal standardValue;
    /**
     * 计量单位 ID
     *
     * 关联 {@link MesMdUnitMeasureDO#getId()}
     */
    private Long unitMeasureId;
    /**
     * 误差上限
     */
    private BigDecimal maxThreshold;
    /**
     * 误差下限
     */
    private BigDecimal minThreshold;
    /**
     * 致命缺陷数量
     */
    private Integer criticalQuantity;
    /**
     * 严重缺陷数量
     */
    private Integer majorQuantity;
    /**
     * 轻微缺陷数量
     */
    private Integer minorQuantity;
    /**
     * 备注
     */
    private String remark;

}
