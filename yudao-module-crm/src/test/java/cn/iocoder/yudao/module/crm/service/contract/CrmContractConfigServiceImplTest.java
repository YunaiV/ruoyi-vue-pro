package cn.iocoder.yudao.module.crm.service.contract;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.contract.vo.config.CrmContractConfigSaveReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractConfigDO;
import cn.iocoder.yudao.module.crm.dal.mysql.contract.CrmContractConfigMapper;
import com.mzt.logapi.context.LogRecordContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.Objects;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link CrmContractConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmContractConfigServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private CrmContractConfigServiceImpl contractConfigService;

    @Mock
    private CrmContractConfigMapper contractConfigMapper;

    @BeforeEach
    public void setUp() {
        LogRecordContext.putEmptySpan();
    }

    @AfterEach
    public void tearDown() {
        LogRecordContext.clear();
    }

    @Test
    public void testSaveContractConfig_insert() {
        // 准备参数
        CrmContractConfigSaveReqVO reqVO = new CrmContractConfigSaveReqVO().setNotifyEnabled(true).setNotifyDays(7);

        // 调用：还没有配置
        contractConfigService.saveContractConfig(reqVO);
        // 断言：新增
        verify(contractConfigMapper).insert(argThat((CrmContractConfigDO config) ->
                Boolean.TRUE.equals(config.getNotifyEnabled()) && Objects.equals(config.getNotifyDays(), 7)));
        verify(contractConfigMapper, never()).updateById(any(CrmContractConfigDO.class));
    }

    @Test
    public void testSaveContractConfig_update() {
        // 准备参数
        CrmContractConfigSaveReqVO reqVO = new CrmContractConfigSaveReqVO().setNotifyEnabled(false);
        // mock 方法（已有配置）
        when(contractConfigMapper.selectOne()).thenReturn(new CrmContractConfigDO().setId(1L).setNotifyEnabled(true));

        // 调用
        contractConfigService.saveContractConfig(reqVO);
        // 断言：覆盖已有的那一条
        verify(contractConfigMapper).updateById(argThat((CrmContractConfigDO config) ->
                Objects.equals(config.getId(), 1L) && Boolean.FALSE.equals(config.getNotifyEnabled())));
        verify(contractConfigMapper, never()).insert(any(CrmContractConfigDO.class));
    }

}
