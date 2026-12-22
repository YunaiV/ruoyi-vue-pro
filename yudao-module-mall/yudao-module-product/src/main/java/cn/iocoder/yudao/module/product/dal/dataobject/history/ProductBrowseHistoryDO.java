package cn.iocoder.yudao.module.product.dal.dataobject.history;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 商品浏览记录 DO
 *
 * @author owen
 */
@TableName("product_browse_history")
@KeySequence("product_browse_history_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductBrowseHistoryDO extends BaseDO {

    /**
     * 记录编号
     */
    @TableId
    private Long id;
    /**
     * 商品 SPU 编号
     *
     * 关联 {@link cn.iocoder.yudao.module.product.dal.dataobject.spu.ProductSpuDO#getId()}
     */
    private Long spuId;
    /**
     * 用户编号
     *
     * 关联 {@link cn.iocoder.yudao.module.member.dal.dataobject.user.MemberUserDO#getId()}
     */
    private Long userId;
    /**
     * 用户是否删除
     */
    private Boolean userDeleted;

}