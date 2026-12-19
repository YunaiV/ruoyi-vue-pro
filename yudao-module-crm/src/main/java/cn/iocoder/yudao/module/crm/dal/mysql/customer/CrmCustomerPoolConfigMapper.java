package cn.iocoder.yudao.module.crm.dal.mysql.customer;

import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerPoolConfigDO;
import org.apache.ibatis.annotations.Mapper;

/**
 * 客户公海配置 Mapper
 *
 * @author Wanwan
 */
@Mapper
public interface CrmCustomerPoolConfigMapper extends BaseMapperX<CrmCustomerPoolConfigDO> {

    /**
     * 查询客户公海配置。一个租户只维护一条配置，按编号升序取第一条
     *
     * @return 客户公海配置，没有配置时为 null
     */
    default CrmCustomerPoolConfigDO selectOne() {
        return selectFirstOne(new LambdaQueryWrapperX<CrmCustomerPoolConfigDO>()
                .orderByAsc(CrmCustomerPoolConfigDO::getId));
    }

}
