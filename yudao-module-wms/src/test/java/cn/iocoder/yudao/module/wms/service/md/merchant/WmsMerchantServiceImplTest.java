package cn.iocoder.yudao.module.wms.service.md.merchant;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.wms.controller.admin.md.merchant.vo.WmsMerchantListReqVO;
import cn.iocoder.yudao.module.wms.controller.admin.md.merchant.vo.WmsMerchantSaveReqVO;
import cn.iocoder.yudao.module.wms.dal.dataobject.md.merchant.WmsMerchantDO;
import cn.iocoder.yudao.module.wms.dal.mysql.md.merchant.WmsMerchantMapper;
import cn.iocoder.yudao.module.wms.enums.md.WmsMerchantTypeEnum;
import cn.iocoder.yudao.module.wms.enums.order.WmsOrderTypeEnum;
import cn.iocoder.yudao.module.wms.service.order.receipt.WmsReceiptOrderService;
import cn.iocoder.yudao.module.wms.service.order.shipment.WmsShipmentOrderService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MERCHANT_CODE_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MERCHANT_HAS_ORDER;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MERCHANT_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MERCHANT_NOT_CUSTOMER;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MERCHANT_NOT_EXISTS;
import static cn.iocoder.yudao.module.wms.enums.ErrorCodeConstants.MERCHANT_NOT_SUPPLIER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * {@link WmsMerchantServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(WmsMerchantServiceImpl.class)
public class WmsMerchantServiceImplTest extends BaseDbUnitTest {

    @Resource
    private WmsMerchantServiceImpl merchantService;

    @Resource
    private WmsMerchantMapper merchantMapper;

    @MockitoBean
    private WmsReceiptOrderService receiptOrderService;
    @MockitoBean
    private WmsShipmentOrderService shipmentOrderService;

    @Test
    public void testCreateMerchant_success() {
        // 准备参数
        WmsMerchantSaveReqVO reqVO = buildSaveReqVO(null, "MER001", "华为", WmsMerchantTypeEnum.SUPPLIER);

        // 调用
        Long merchantId = merchantService.createMerchant(reqVO);
        // 断言
        WmsMerchantDO merchant = merchantMapper.selectById(merchantId);
        assertNotNull(merchant);
        assertEquals("MER001", merchant.getCode());
        assertEquals("华为", merchant.getName());
        assertEquals(WmsMerchantTypeEnum.SUPPLIER.getType(), merchant.getType());
    }

    @Test
    public void testCreateMerchant_codeDuplicate() {
        // mock 数据
        createMerchant("MER001", "华为", WmsMerchantTypeEnum.SUPPLIER);
        // 准备参数
        WmsMerchantSaveReqVO reqVO = buildSaveReqVO(null, "MER001", "小米", WmsMerchantTypeEnum.SUPPLIER);

        // 调用，并断言异常
        assertServiceException(() -> merchantService.createMerchant(reqVO), MERCHANT_CODE_DUPLICATE);
    }

    @Test
    public void testCreateMerchant_nameDuplicate() {
        // mock 数据
        createMerchant("MER001", "华为", WmsMerchantTypeEnum.SUPPLIER);
        // 准备参数
        WmsMerchantSaveReqVO reqVO = buildSaveReqVO(null, "MER002", "华为", WmsMerchantTypeEnum.CUSTOMER);

        // 调用，并断言异常
        assertServiceException(() -> merchantService.createMerchant(reqVO), MERCHANT_NAME_DUPLICATE);
    }

    @Test
    public void testUpdateMerchant_success() {
        // mock 数据
        WmsMerchantDO merchant = createMerchant("MER001", "华为", WmsMerchantTypeEnum.SUPPLIER);
        // 准备参数：编号、名称不变，调整类型
        WmsMerchantSaveReqVO reqVO = buildSaveReqVO(merchant.getId(), "MER001", "华为",
                WmsMerchantTypeEnum.CUSTOMER_SUPPLIER);

        // 调用
        merchantService.updateMerchant(reqVO);
        // 断言：和自己的编号、名称相同，不算重复
        assertEquals(WmsMerchantTypeEnum.CUSTOMER_SUPPLIER.getType(),
                merchantMapper.selectById(merchant.getId()).getType());
    }

    @Test
    public void testUpdateMerchant_notExists() {
        // 准备参数
        WmsMerchantSaveReqVO reqVO = buildSaveReqVO(999L, "MER001", "华为", WmsMerchantTypeEnum.SUPPLIER);

        // 调用，并断言异常
        assertServiceException(() -> merchantService.updateMerchant(reqVO), MERCHANT_NOT_EXISTS);
    }

    @Test
    public void testDeleteMerchant_success() {
        // mock 数据
        WmsMerchantDO merchant = createMerchant("MER001", "华为", WmsMerchantTypeEnum.SUPPLIER);

        // 调用
        merchantService.deleteMerchant(merchant.getId());
        // 断言
        assertNull(merchantMapper.selectById(merchant.getId()));
    }

    @Test
    public void testDeleteMerchant_hasReceiptOrder() {
        // mock 数据
        WmsMerchantDO merchant = createMerchant("MER001", "华为", WmsMerchantTypeEnum.SUPPLIER);
        // mock 方法（往来企业已被入库单使用）
        when(receiptOrderService.getReceiptOrderCountByMerchantId(merchant.getId())).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> merchantService.deleteMerchant(merchant.getId()), MERCHANT_HAS_ORDER,
                WmsOrderTypeEnum.RECEIPT.getName());
        // 断言：往来企业未被删除
        assertNotNull(merchantMapper.selectById(merchant.getId()));
    }

    @Test
    public void testDeleteMerchant_hasShipmentOrder() {
        // mock 数据
        WmsMerchantDO merchant = createMerchant("MER001", "华为", WmsMerchantTypeEnum.CUSTOMER);
        // mock 方法（往来企业已被出库单使用）
        when(shipmentOrderService.getShipmentOrderCountByMerchantId(merchant.getId())).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> merchantService.deleteMerchant(merchant.getId()), MERCHANT_HAS_ORDER,
                WmsOrderTypeEnum.SHIPMENT.getName());
        // 断言：往来企业未被删除
        assertNotNull(merchantMapper.selectById(merchant.getId()));
    }

    @Test
    public void testValidateSupplierMerchantExists() {
        // mock 数据
        WmsMerchantDO supplier = createMerchant("MER001", "供应商", WmsMerchantTypeEnum.SUPPLIER);
        WmsMerchantDO customerSupplier = createMerchant("MER002", "客户兼供应商", WmsMerchantTypeEnum.CUSTOMER_SUPPLIER);
        WmsMerchantDO customer = createMerchant("MER003", "客户", WmsMerchantTypeEnum.CUSTOMER);

        // 调用：供应商、客户/供应商
        WmsMerchantDO supplierResult = merchantService.validateSupplierMerchantExists(supplier.getId());
        WmsMerchantDO customerSupplierResult = merchantService.validateSupplierMerchantExists(
                customerSupplier.getId());
        // 断言：都可以作为供应商
        assertEquals(supplier.getId(), supplierResult.getId());
        assertEquals(customerSupplier.getId(), customerSupplierResult.getId());

        // 调用，并断言异常：客户不能作为供应商
        assertServiceException(() -> merchantService.validateSupplierMerchantExists(customer.getId()),
                MERCHANT_NOT_SUPPLIER);

        // 调用，并断言异常：往来企业不存在
        assertServiceException(() -> merchantService.validateSupplierMerchantExists(999L), MERCHANT_NOT_EXISTS);
    }

    @Test
    public void testValidateCustomerMerchantExists() {
        // mock 数据
        WmsMerchantDO supplier = createMerchant("MER001", "供应商", WmsMerchantTypeEnum.SUPPLIER);
        WmsMerchantDO customerSupplier = createMerchant("MER002", "客户兼供应商", WmsMerchantTypeEnum.CUSTOMER_SUPPLIER);
        WmsMerchantDO customer = createMerchant("MER003", "客户", WmsMerchantTypeEnum.CUSTOMER);

        // 调用：客户、客户/供应商
        WmsMerchantDO customerResult = merchantService.validateCustomerMerchantExists(customer.getId());
        WmsMerchantDO customerSupplierResult = merchantService.validateCustomerMerchantExists(
                customerSupplier.getId());
        // 断言：都可以作为客户
        assertEquals(customer.getId(), customerResult.getId());
        assertEquals(customerSupplier.getId(), customerSupplierResult.getId());

        // 调用，并断言异常：供应商不能作为客户
        assertServiceException(() -> merchantService.validateCustomerMerchantExists(supplier.getId()),
                MERCHANT_NOT_CUSTOMER);

        // 调用，并断言异常：往来企业不存在
        assertServiceException(() -> merchantService.validateCustomerMerchantExists(999L), MERCHANT_NOT_EXISTS);
    }

    @Test
    public void testGetMerchantList_types() {
        // mock 数据
        WmsMerchantDO supplier = createMerchant("MER001", "供应商", WmsMerchantTypeEnum.SUPPLIER);
        WmsMerchantDO customerSupplier = createMerchant("MER002", "客户兼供应商", WmsMerchantTypeEnum.CUSTOMER_SUPPLIER);
        createMerchant("MER003", "客户", WmsMerchantTypeEnum.CUSTOMER);
        // 准备参数：同时按供应商、客户/供应商两种类型筛选
        WmsMerchantListReqVO reqVO = new WmsMerchantListReqVO();
        reqVO.setTypes(Arrays.asList(WmsMerchantTypeEnum.SUPPLIER.getType(),
                WmsMerchantTypeEnum.CUSTOMER_SUPPLIER.getType()));

        // 调用
        List<WmsMerchantDO> list = merchantService.getMerchantList(reqVO);
        // 断言
        assertEquals(new HashSet<>(Arrays.asList(supplier.getId(), customerSupplier.getId())),
                convertSet(list, WmsMerchantDO::getId));
    }

    private WmsMerchantDO createMerchant(String code, String name, WmsMerchantTypeEnum type) {
        WmsMerchantDO merchant = WmsMerchantDO.builder().code(code).name(name).type(type.getType()).build();
        merchantMapper.insert(merchant);
        return merchant;
    }

    private static WmsMerchantSaveReqVO buildSaveReqVO(Long id, String code, String name, WmsMerchantTypeEnum type) {
        WmsMerchantSaveReqVO reqVO = new WmsMerchantSaveReqVO();
        reqVO.setId(id);
        reqVO.setCode(code);
        reqVO.setName(name);
        reqVO.setType(type.getType());
        return reqVO;
    }

}
