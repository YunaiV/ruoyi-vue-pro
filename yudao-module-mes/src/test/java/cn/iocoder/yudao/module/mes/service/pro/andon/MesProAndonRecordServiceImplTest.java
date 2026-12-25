package cn.iocoder.yudao.module.mes.service.pro.andon;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.andon.vo.record.MesProAndonRecordCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.andon.MesProAndonConfigDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.andon.MesProAndonRecordDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.andon.MesProAndonRecordMapper;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesProAndonRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesProAndonRecordServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesProAndonRecordServiceImpl andonRecordService;

    @Mock
    private MesProAndonRecordMapper andonRecordMapper;
    @Mock
    private MesMdWorkstationService workstationService;
    @Mock
    private MesProAndonConfigService andonConfigService;

    @Test
    public void testCreateAndonRecord_validateWorkstationEnable() {
        // 准备参数
        MesProAndonRecordCreateReqVO reqVO = new MesProAndonRecordCreateReqVO();
        reqVO.setConfigId(1L);
        reqVO.setWorkstationId(2L);
        // mock 方法
        when(andonConfigService.validateAndonConfigExists(1L))
                .thenReturn(new MesProAndonConfigDO().setReason("缺料").setLevel(1));

        // 调用
        andonRecordService.createAndonRecord(reqVO);
        // 断言
        verify(workstationService).validateWorkstationExistsAndEnable(2L);
        verify(andonRecordMapper).insert(any(MesProAndonRecordDO.class));
    }

}
