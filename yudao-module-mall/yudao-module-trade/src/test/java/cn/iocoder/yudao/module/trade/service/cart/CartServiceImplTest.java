package cn.iocoder.yudao.module.trade.service.cart;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.api.sku.ProductSkuApi;
import cn.iocoder.yudao.module.product.api.sku.dto.ProductSkuRespDTO;
import cn.iocoder.yudao.module.product.api.spu.ProductSpuApi;
import cn.iocoder.yudao.module.trade.controller.app.cart.vo.AppCartAddReqVO;
import cn.iocoder.yudao.module.trade.controller.app.cart.vo.AppCartUpdateCountReqVO;
import cn.iocoder.yudao.module.trade.controller.app.cart.vo.AppCartUpdateSelectedReqVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.cart.CartDO;
import cn.iocoder.yudao.module.trade.dal.mysql.cart.CartMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.SetUtils.asSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.SKU_NOT_EXISTS;
import static cn.iocoder.yudao.module.product.enums.ErrorCodeConstants.SKU_STOCK_NOT_ENOUGH;
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.CARD_ITEM_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link CartServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(CartServiceImpl.class)
public class CartServiceImplTest extends BaseDbUnitTest {

    @Resource
    private CartServiceImpl cartService;

    @Resource
    private CartMapper cartMapper;

    @MockitoBean
    private ProductSpuApi productSpuApi;
    @MockitoBean
    private ProductSkuApi productSkuApi;

    @Test
    public void testAddCart_insert() {
        // 准备参数
        Long userId = 1L;
        AppCartAddReqVO reqVO = new AppCartAddReqVO().setSkuId(10L).setCount(3);
        // mock 方法
        when(productSkuApi.getSku(eq(10L))).thenReturn(new ProductSkuRespDTO().setId(10L).setSpuId(20L).setStock(10));

        // 调用
        Long cartId = cartService.addCart(userId, reqVO);
        // 断言
        List<CartDO> carts = cartMapper.selectList();
        assertEquals(1, carts.size());
        CartDO cart = carts.get(0);
        assertEquals(cartId, cart.getId());
        assertEquals(userId, cart.getUserId());
        assertEquals(20L, cart.getSpuId());
        assertEquals(10L, cart.getSkuId());
        assertEquals(3, cart.getCount());
        assertTrue(cart.getSelected());
    }

    @Test
    public void testAddCart_mergeBelowStock() {
        // 准备参数
        Long userId = 1L;
        AppCartAddReqVO reqVO = new AppCartAddReqVO().setSkuId(10L).setCount(2);
        // mock 数据
        CartDO dbCart = insertCart(100L, userId, 10L, 3, false);
        // mock 方法
        when(productSkuApi.getSku(eq(10L))).thenReturn(new ProductSkuRespDTO().setId(10L).setSpuId(20L).setStock(10));

        // 调用
        Long cartId = cartService.addCart(userId, reqVO);
        // 断言：合并到原购物项，并重新选中
        assertEquals(dbCart.getId(), cartId);
        List<CartDO> carts = cartMapper.selectList();
        assertEquals(1, carts.size());
        assertEquals(5, carts.get(0).getCount());
        assertTrue(carts.get(0).getSelected());
    }

    @Test
    public void testAddCart_mergeEqualsStock() {
        // 准备参数
        Long userId = 1L;
        AppCartAddReqVO reqVO = new AppCartAddReqVO().setSkuId(10L).setCount(4);
        // mock 数据
        CartDO dbCart = insertCart(100L, userId, 10L, 6, true);
        // mock 方法
        when(productSkuApi.getSku(eq(10L))).thenReturn(new ProductSkuRespDTO().setId(10L).setSpuId(20L).setStock(10));

        // 调用
        Long cartId = cartService.addCart(userId, reqVO);
        // 断言
        assertEquals(dbCart.getId(), cartId);
        assertEquals(10, cartMapper.selectById(cartId).getCount());
    }

    @Test
    public void testAddCart_mergeOverStock() {
        // 准备参数：本次数量、已有数量都未超过库存，但合并后超过
        Long userId = 1L;
        AppCartAddReqVO reqVO = new AppCartAddReqVO().setSkuId(10L).setCount(3);
        // mock 数据
        CartDO dbCart = insertCart(100L, userId, 10L, 8, false);
        // mock 方法
        when(productSkuApi.getSku(eq(10L))).thenReturn(new ProductSkuRespDTO().setId(10L).setSpuId(20L).setStock(10));

        // 调用，并断言异常
        assertServiceException(() -> cartService.addCart(userId, reqVO), SKU_STOCK_NOT_ENOUGH);
        // 断言：没有新增购物项，原购物项未被修改
        List<CartDO> carts = cartMapper.selectList();
        assertEquals(1, carts.size());
        assertEquals(dbCart.getId(), carts.get(0).getId());
        assertEquals(8, carts.get(0).getCount());
        assertFalse(carts.get(0).getSelected());
    }

    @Test
    public void testAddCart_skuNotExists() {
        // 准备参数
        Long userId = 1L;
        AppCartAddReqVO reqVO = new AppCartAddReqVO().setSkuId(10L).setCount(1);
        // mock 数据
        CartDO dbCart = insertCart(100L, userId, 10L, 1, true);
        // mock 方法：SKU 已被删除
        when(productSkuApi.getSku(eq(10L))).thenReturn(null);

        // 调用，并断言异常
        assertServiceException(() -> cartService.addCart(userId, reqVO), SKU_NOT_EXISTS);
        // 断言：没有新增购物项，原购物项未被修改
        List<CartDO> carts = cartMapper.selectList();
        assertEquals(1, carts.size());
        assertEquals(dbCart.getId(), carts.get(0).getId());
        assertEquals(1, carts.get(0).getCount());
    }

    @Test
    public void testUpdateCartCount_equalsStock() {
        // 准备参数
        Long userId = 1L;
        AppCartUpdateCountReqVO reqVO = new AppCartUpdateCountReqVO().setId(100L).setCount(10);
        // mock 数据
        insertCart(100L, userId, 10L, 3, true);
        // mock 方法
        when(productSkuApi.getSku(eq(10L))).thenReturn(new ProductSkuRespDTO().setId(10L).setSpuId(20L).setStock(10));

        // 调用
        cartService.updateCartCount(userId, reqVO);
        // 断言
        assertEquals(10, cartMapper.selectById(100L).getCount());
    }

    @Test
    public void testUpdateCartCount_overStock() {
        // 准备参数
        Long userId = 1L;
        AppCartUpdateCountReqVO reqVO = new AppCartUpdateCountReqVO().setId(100L).setCount(11);
        // mock 数据
        insertCart(100L, userId, 10L, 3, true);
        // mock 方法
        when(productSkuApi.getSku(eq(10L))).thenReturn(new ProductSkuRespDTO().setId(10L).setSpuId(20L).setStock(10));

        // 调用，并断言异常
        assertServiceException(() -> cartService.updateCartCount(userId, reqVO), SKU_STOCK_NOT_ENOUGH);
        // 断言：数量不变
        assertEquals(3, cartMapper.selectById(100L).getCount());
    }

    @Test
    public void testUpdateCartCount_otherUser() {
        // mock 数据（别人的购物项）
        CartDO otherUserCart = insertCart(100L, 2L, 10L, 3, true);
        // 准备参数
        AppCartUpdateCountReqVO reqVO = new AppCartUpdateCountReqVO().setId(otherUserCart.getId()).setCount(5);

        // 调用，并断言异常
        assertServiceException(() -> cartService.updateCartCount(1L, reqVO), CARD_ITEM_NOT_FOUND);
        // 断言：别人的购物项数量不变，也没有去查商品
        assertEquals(3, cartMapper.selectById(otherUserCart.getId()).getCount());
        verifyNoInteractions(productSkuApi);
    }

    @Test
    public void testUpdateCartListSelected_onlyOwnCart() {
        // mock 数据
        CartDO cart = insertCart(100L, 1L, 10L, 2, true);
        CartDO otherUserCart = insertCart(200L, 2L, 10L, 2, true);
        // 准备参数
        AppCartUpdateSelectedReqVO reqVO = new AppCartUpdateSelectedReqVO()
                .setIds(Arrays.asList(cart.getId(), otherUserCart.getId())).setSelected(false);

        // 调用
        cartService.updateCartListSelected(1L, reqVO);
        // 断言
        assertFalse(cartMapper.selectById(cart.getId()).getSelected());
        // 断言：别人的购物项不受影响
        assertTrue(cartMapper.selectById(otherUserCart.getId()).getSelected());
    }

    @Test
    public void testDeleteCartList_onlyOwnCart() {
        // mock 数据
        CartDO cart = insertCart(100L, 1L, 10L, 2, true);
        CartDO otherUserCart = insertCart(200L, 2L, 10L, 2, true);

        // 调用
        cartService.deleteCartList(1L, Arrays.asList(cart.getId(), otherUserCart.getId()));
        // 断言
        assertNull(cartMapper.selectById(cart.getId()));
        // 断言：别人的购物项不受影响
        assertNotNull(cartMapper.selectById(otherUserCart.getId()));
    }

    @Test
    public void testGetCartCount_onlyOwnSelected() {
        // mock 数据（自己选中 2 件、未选中 3 件；别人选中 5 件）
        insertCart(100L, 1L, 10L, 2, true);
        insertCart(101L, 1L, 11L, 3, false);
        insertCart(200L, 2L, 10L, 5, true);

        // 调用
        Integer count = cartService.getCartCount(1L);
        // 断言
        assertEquals(2, count);
    }

    @Test
    public void testGetCartList_byIdsOnlyOwnCart() {
        // mock 数据
        CartDO cart = insertCart(100L, 1L, 10L, 2, true);
        CartDO otherUserCart = insertCart(200L, 2L, 10L, 2, true);

        // 调用
        List<CartDO> list = cartService.getCartList(1L, asSet(cart.getId(), otherUserCart.getId()));
        // 断言
        assertEquals(1, list.size());
        assertEquals(cart.getId(), list.get(0).getId());
    }

    private CartDO insertCart(Long id, Long userId, Long skuId, Integer count, Boolean selected) {
        CartDO cart = new CartDO().setId(id).setUserId(userId).setSpuId(skuId * 2).setSkuId(skuId)
                .setCount(count).setSelected(selected);
        cartMapper.insert(cart);
        return cart;
    }

}
