package cn.iocoder.yudao.module.crm.dal.mysql.customer;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerLimitConfigDO;
import cn.iocoder.yudao.module.crm.enums.customer.CrmCustomerLimitConfigTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link CrmCustomerLimitConfigMapper} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmCustomerLimitConfigMapperTest extends BaseDbUnitTest {

    @Resource
    private CrmCustomerLimitConfigMapper customerLimitConfigMapper;

    @Test
    public void testSelectListByTypeAndUserIdAndDeptId() {
        // mock 数据：按用户命中、按部门命中、都不命中、类型不匹配的配置
        Integer type = CrmCustomerLimitConfigTypeEnum.CUSTOMER_OWNER_LIMIT.getType();
        CrmCustomerLimitConfigDO userConfig = insertConfig(type, Arrays.asList(100L, 101L), Collections.singletonList(900L));
        CrmCustomerLimitConfigDO deptConfig = insertConfig(type, Collections.singletonList(200L), Arrays.asList(10L, 11L));
        insertConfig(type, Collections.singletonList(1000L), Collections.singletonList(110L));
        insertConfig(CrmCustomerLimitConfigTypeEnum.CUSTOMER_LOCK_LIMIT.getType(),
                Collections.singletonList(100L), Collections.singletonList(10L));

        // 调用
        List<CrmCustomerLimitConfigDO> list = customerLimitConfigMapper.selectListByTypeAndUserIdAndDeptId(type, 100L, 10L);
        // 断言：用户或部门命中其一即可；编号是完整匹配，不是前缀匹配
        assertEquals(new HashSet<>(Arrays.asList(userConfig.getId(), deptConfig.getId())),
                convertSet(list, CrmCustomerLimitConfigDO::getId));
    }

    private CrmCustomerLimitConfigDO insertConfig(Integer type, List<Long> userIds, List<Long> deptIds) {
        CrmCustomerLimitConfigDO config = new CrmCustomerLimitConfigDO().setType(type)
                .setUserIds(userIds).setDeptIds(deptIds).setMaxCount(10).setDealCountEnabled(true);
        customerLimitConfigMapper.insert(config);
        return config;
    }

}
