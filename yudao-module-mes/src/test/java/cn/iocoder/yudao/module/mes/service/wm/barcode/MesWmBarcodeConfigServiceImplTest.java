package cn.iocoder.yudao.module.mes.service.wm.barcode;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.barcode.MesWmBarcodeConfigDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.barcode.MesWmBarcodeConfigMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link MesWmBarcodeConfigServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesWmBarcodeConfigServiceImpl.class)
public class MesWmBarcodeConfigServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesWmBarcodeConfigServiceImpl barcodeConfigService;

    @Resource
    private MesWmBarcodeConfigMapper barcodeConfigMapper;

    @MockitoBean
    private MesWmBarcodeService barcodeService;

    @Test
    public void testGetBarcodeConfigListByBizTypes() {
        // mock 数据
        MesWmBarcodeConfigDO dbConfig = randomPojo(MesWmBarcodeConfigDO.class, o -> o.setBizType(102));
        barcodeConfigMapper.insert(dbConfig);
        // mock 数据（bizType 不匹配）
        barcodeConfigMapper.insert(randomPojo(MesWmBarcodeConfigDO.class, o -> o.setBizType(104)));

        // 调用
        List<MesWmBarcodeConfigDO> list = barcodeConfigService.getBarcodeConfigListByBizTypes(Arrays.asList(102, 103));
        // 断言
        assertEquals(1, list.size());
        assertPojoEquals(dbConfig, list.get(0));
    }

    @Test
    public void testGetBarcodeConfigListByBizTypes_empty() {
        // 调用，并断言
        assertTrue(barcodeConfigService.getBarcodeConfigListByBizTypes(Collections.emptyList()).isEmpty());
    }

}
