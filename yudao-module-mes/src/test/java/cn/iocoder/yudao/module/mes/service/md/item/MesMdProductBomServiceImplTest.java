package cn.iocoder.yudao.module.mes.service.md.item;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.bom.MesMdProductBomSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdProductBomDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesMdProductBomMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.math.BigDecimal;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_ITEM_NOT_EXISTS;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesMdProductBomServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class MesMdProductBomServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private MesMdProductBomServiceImpl productBomService;

    @Mock
    private MesMdProductBomMapper productBomMapper;
    @Mock
    private MesMdItemService itemService;

    @Test
    public void testCreateProductBom_success() {
        // 准备参数
        MesMdProductBomSaveReqVO reqVO = new MesMdProductBomSaveReqVO()
                .setItemId(1L).setBomItemId(2L).setQuantity(BigDecimal.ONE);

        // 调用
        productBomService.createProductBom(reqVO);
        // 断言：产品只校验存在，BOM 物料校验存在且启用
        verify(itemService).validateItemExists(1L);
        verify(itemService, never()).validateItemExistsAndEnable(1L);
        verify(itemService).validateItemExistsAndEnable(2L);
        verify(productBomMapper).insert(any(MesMdProductBomDO.class));
    }

    @Test
    public void testUpdateProductBom_bomItemInvalid() {
        // 准备参数：BOM 物料保持原值
        MesMdProductBomSaveReqVO reqVO = new MesMdProductBomSaveReqVO()
                .setId(10L).setItemId(1L).setBomItemId(2L).setQuantity(BigDecimal.ONE);
        // mock 方法（BOM 物料未通过存在且启用的校验）
        when(productBomMapper.selectById(10L))
                .thenReturn(new MesMdProductBomDO().setId(10L).setItemId(1L).setBomItemId(2L));
        when(itemService.validateItemExistsAndEnable(2L)).thenThrow(exception(MD_ITEM_NOT_EXISTS));

        // 调用，并断言异常
        assertServiceException(() -> productBomService.updateProductBom(reqVO), MD_ITEM_NOT_EXISTS);
        // 断言：未更新
        verify(productBomMapper, never()).updateById(any(MesMdProductBomDO.class));
    }

}
