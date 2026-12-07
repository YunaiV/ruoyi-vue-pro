package cn.iocoder.yudao.module.wms.service.md.item;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.md.item.vo.brand.WmsItemBrandSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.item.WmsItemBrandDO;
import cn.iocoder.yudao.module.wms.dal.mysql.md.item.WmsItemBrandMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_BRAND_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_BRAND_HAS_ITEM;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_BRAND_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.ITEM_BRAND_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * {@link WmsItemBrandServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsItemBrandServiceImpl.class)
public class WmsItemBrandServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsItemBrandServiceImpl brandService;

    @Resource
    private WmsItemBrandMapper brandMapper;

    @MockitoBean
    private WmsItemService itemService;

    @Test
    public void testCreateItemBrand_nameDuplicate() {
        // mock 数据
        brandMapper.insert(createBrand("B001", "华为"));
        // 准备参数
        WmsItemBrandSaveReqVO reqVO = createBrandSaveReqVO(null, "B002", "华为");

        // 调用，并断言异常
        assertServiceException(() -> brandService.createItemBrand(reqVO), ITEM_BRAND_NAME_DUPLICATE);
    }

    @Test
    public void testUpdateItemBrand_nameDuplicate() {
        // mock 数据
        brandMapper.insert(createBrand("B001", "华为"));
        WmsItemBrandDO brand = createBrand("B002", "小米");
        brandMapper.insert(brand);
        // 准备参数
        WmsItemBrandSaveReqVO reqVO = createBrandSaveReqVO(brand.getId(), "B002", "华为");

        // 调用，并断言异常
        assertServiceException(() -> brandService.updateItemBrand(reqVO), ITEM_BRAND_NAME_DUPLICATE);
    }

    @Test
    public void testCreateItemBrand_codeDuplicate() {
        // mock 数据
        brandMapper.insert(createBrand("B001", "华为"));
        // 准备参数
        WmsItemBrandSaveReqVO reqVO = createBrandSaveReqVO(null, "B001", "小米");

        // 调用，并断言异常
        assertServiceException(() -> brandService.createItemBrand(reqVO), ITEM_BRAND_CODE_DUPLICATE);
    }

    @Test
    public void testUpdateItemBrand_success() {
        // mock 数据
        WmsItemBrandDO brand = createBrand("B001", "华为");
        brandMapper.insert(brand);
        // 准备参数：编号不变，只修改名称
        WmsItemBrandSaveReqVO reqVO = createBrandSaveReqVO(brand.getId(), "B001", "华为终端");

        // 调用
        brandService.updateItemBrand(reqVO);
        // 断言：和自己的编号相同，不算重复
        assertEquals("华为终端", brandMapper.selectById(brand.getId()).getName());
    }

    @Test
    public void testUpdateItemBrand_notExists() {
        // 准备参数
        WmsItemBrandSaveReqVO reqVO = createBrandSaveReqVO(999L, "B001", "华为");

        // 调用，并断言异常
        assertServiceException(() -> brandService.updateItemBrand(reqVO), ITEM_BRAND_NOT_EXISTS);
    }

    @Test
    public void testDeleteItemBrand_success() {
        // mock 数据
        WmsItemBrandDO brand = createBrand("B001", "华为");
        brandMapper.insert(brand);

        // 调用
        brandService.deleteItemBrand(brand.getId());
        // 断言
        assertNull(brandMapper.selectById(brand.getId()));
    }

    @Test
    public void testDeleteItemBrand_hasItem() {
        // mock 数据
        WmsItemBrandDO brand = createBrand("B001", "华为");
        brandMapper.insert(brand);
        // mock 方法（品牌下存在商品）
        when(itemService.getItemCountByBrandId(brand.getId())).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> brandService.deleteItemBrand(brand.getId()), ITEM_BRAND_HAS_ITEM);
        // 断言：品牌未被删除
        assertNotNull(brandMapper.selectById(brand.getId()));
    }

    private static WmsItemBrandDO createBrand(String code, String name) {
        return WmsItemBrandDO.builder()
                .code(code)
                .name(name)
                .build();
    }

    private static WmsItemBrandSaveReqVO createBrandSaveReqVO(Long id, String code, String name) {
        WmsItemBrandSaveReqVO reqVO = new WmsItemBrandSaveReqVO();
        reqVO.setId(id);
        reqVO.setCode(code);
        reqVO.setName(name);
        return reqVO;
    }

}
