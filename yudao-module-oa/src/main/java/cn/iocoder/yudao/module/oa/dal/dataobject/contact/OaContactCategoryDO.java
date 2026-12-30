package cn.iocoder.yudao.module.oa.dal.dataobject.contact;

import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * OA 联系人分类 DO
 *
 * @author 芋道源码
 */
@TableName("oa_contact_category")
@KeySequence("oa_contact_category_seq")
@Data
public class OaContactCategoryDO extends BaseDO {

    /**
     * 分类编号
     */
    @TableId
    private Long id;
    /**
     * 用户编号
     *
     * 关联 AdminUserDO 的 id 字段
     */
    private Long userId;
    /**
     * 分类名称
     */
    private String name;
    /**
     * 显示顺序
     */
    private Integer sort;

}
