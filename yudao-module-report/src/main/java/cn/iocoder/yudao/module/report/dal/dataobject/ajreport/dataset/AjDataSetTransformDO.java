package cn.iocoder.yudao.module.report.dal.dataobject.ajreport.dataset;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformStageEnum;
import cn.iocoder.yudao.module.report.enums.ajreport.dataset.AjDataSetTransformTypeEnum;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.*;

/**
 * AJ 数据集数据转换 DO
 *
 * 独立子表：取数时按数据集编码查询，按 {@link #sort} 依次执行，脚本类转换单独做权限判断；
 * 随数据集保存：按编号和库里的比对，匹配的修改（含执行顺序）、其余新增、提交里没有的逻辑删除；
 * 没有状态、版本号，由数据集的版本号保护
 *
 * @author 芋道源码
 */
@TableName("report_aj_data_set_transform")
@KeySequence("report_aj_data_set_transform_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@TenantIgnore
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AjDataSetTransformDO extends BaseDO {

    /**
     * 编号
     */
    @TableId
    private Long id;
    /**
     * 数据集编码
     *
     * 关联 {@link AjDataSetDO#getCode()}
     */
    private String setCode;
    /**
     * 转换类型
     *
     * 枚举 {@link AjDataSetTransformTypeEnum}
     */
    private String type;
    /**
     * 转换脚本，与 AJ-Report 的 transform_script 同名，数据集导入导出也用 transformScript 键。按 {@link #type} 区分：
     *
     * 1. js：JS 脚本，入口函数 dataTransform
     * 2. javaBean：Groovy 脚本
     * 3. dict：AJ 原版的字段映射 JSON，格式为 {字段: {键: 显示值}}，例如 {"status":{"0":"禁用","1":"启用"}}；
     *    这是报表自己的转换配置，不读取宿主 system 字典
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String transformScript;
    /**
     * 执行阶段：前置处理、后置转换；保存时空白按后置写入，旧数据由列默认值补为后置
     *
     * 枚举 {@link AjDataSetTransformStageEnum}
     */
    private String stage;
    /**
     * 排序，升序依次执行；前置、后置各自按排序执行
     */
    private Integer sort;

}
