package cn.iocoder.yudao.module.mes.service.pro.workrecord;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workrecord.MesProWorkRecordDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workrecord.MesProWorkRecordLogDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workrecord.MesProWorkRecordLogMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workrecord.MesProWorkRecordMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkRecordTypeEnum;
import cn.iocoder.yudao.module.mes.service.md.workstation.MesMdWorkstationService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link MesProWorkRecordServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesProWorkRecordServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesProWorkRecordServiceImpl workRecordService;

    @Mock
    private MesProWorkRecordLogMapper workRecordLogMapper;
    @Mock
    private MesProWorkRecordMapper workRecordMapper;
    @Mock
    private MesMdWorkstationService workstationService;

    @Test
    public void testClockInWorkRecord_validateWorkstationEnable() {
        // 调用
        workRecordService.clockInWorkRecord(1L, 2L);
        // 断言
        verify(workstationService).validateWorkstationExistsAndEnable(2L);
        verify(workRecordLogMapper).insert(any(MesProWorkRecordLogDO.class));
        verify(workRecordMapper).insert(any(MesProWorkRecordDO.class));
    }

    @Test
    public void testClockOutWorkRecord_notValidateWorkstation() {
        // mock 方法
        MesProWorkRecordDO record = MesProWorkRecordDO.builder().id(10L).userId(1L).workstationId(2L)
                .type(MesProWorkRecordTypeEnum.CLOCK_IN.getType()).build();
        when(workRecordMapper.selectByUserId(1L)).thenReturn(record);

        // 调用
        workRecordService.clockOutWorkRecord(1L);
        // 断言：下工不校验工作站，停用后仍可下工
        verifyNoInteractions(workstationService);
        verify(workRecordLogMapper).insert(any(MesProWorkRecordLogDO.class));
        verify(workRecordMapper).updateById(any(MesProWorkRecordDO.class));
    }

}
