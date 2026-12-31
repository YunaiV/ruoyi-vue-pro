package cn.iocoder.yudao.module.mes.service.wm.sn;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.sn.vo.MesWmSnGenerateReqVO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.sn.MesWmSnMapper;
import cn.iocoder.yudao.module.mes.enums.md.autocode.MesMdAutoCodeRuleCodeEnum;
import cn.iocoder.yudao.module.mes.service.md.autocode.MesMdAutoCodeRecordService;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmSnServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesWmSnServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesWmSnServiceImpl snService;

    @Mock
    private MesWmSnMapper snMapper;
    @Mock
    private MesMdAutoCodeRecordService autoCodeRecordService;
    @Mock
    private MesMdItemService itemService;
    @Mock
    private MesWmBarcodeService barcodeService;

    @Test
    public void testGenerateSnCodes_validateItemEnable() {
        // 准备参数
        MesWmSnGenerateReqVO reqVO = new MesWmSnGenerateReqVO();
        reqVO.setItemId(1L);
        reqVO.setCount(1);
        // mock 方法
        when(autoCodeRecordService.generateAutoCode(MesMdAutoCodeRuleCodeEnum.WM_SN_CODE.getCode()))
                .thenReturn("SN001");

        // 调用
        snService.generateSnCodes(reqVO);
        // 断言
        verify(itemService).validateItemExistsAndEnable(1L);
        verify(snMapper).insertBatch(anyCollection());
    }

}
