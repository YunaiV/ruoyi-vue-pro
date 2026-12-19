package cn.iocoder.yudao.module.trade.service.cart;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.product.api.sku.ProductSkuApi;
import cn.iocoder.yudao.module.product.api.spu.ProductSpuApi;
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
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.CARD_ITEM_NOT_FOUND;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * {@link CartServiceImpl} 的单元测试类，基于 H2 验证购物项的用户归属条件
 *
 * 纯 Mock 的编排用例见 {@link CartServiceImplTest}
 *
 * @author 芋道源码
 */
@Import(CartServiceImpl.class)
public class CartServiceTest extends BaseDbUnitTest {

    @Resource
    private CartServiceImpl cartService;

    @Resource
    private CartMapper cartMapper;

    @MockitoBean
    private ProductSpuApi productSpuApi;
    @MockitoBean
    private ProductSkuApi productSkuApi;

    @Test
    public void testUpdateCartCount_otherUser() {
        // mock 数据（别人的购物项）
        CartDO otherUserCart = insertCart(1L, 2L, 10L, 3, true);
        // 准备参数
        AppCartUpdateCountReqVO reqVO = new AppCartUpdateCountReqVO().setId(otherUserCart.getId()).setCount(5);

        // 调用，并断言异常
        assertServiceException(() -> cartService.updateCartCount(1L, reqVO), CARD_ITEM_NOT_FOUND);
        // 断言：别人的购物项数量不变，也没有去查商品
        assertEquals(Integer.valueOf(3), cartMapper.selectById(otherUserCart.getId()).getCount());
        verifyNoInteractions(productSkuApi);
    }

    @Test
    public void testUpdateCartListSelected_onlyOwnCart() {
        // mock 数据
        CartDO cart = insertCart(1L, 1L, 10L, 2, true);
        CartDO otherUserCart = insertCart(2L, 2L, 10L, 2, true);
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
        CartDO cart = insertCart(1L, 1L, 10L, 2, true);
        CartDO otherUserCart = insertCart(2L, 2L, 10L, 2, true);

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
        insertCart(1L, 1L, 10L, 2, true);
        insertCart(2L, 1L, 11L, 3, false);
        insertCart(3L, 2L, 10L, 5, true);

        // 调用
        Integer count = cartService.getCartCount(1L);
        // 断言
        assertEquals(Integer.valueOf(2), count);
    }

    @Test
    public void testGetCartList_byIdsOnlyOwnCart() {
        // mock 数据
        CartDO cart = insertCart(1L, 1L, 10L, 2, true);
        CartDO otherUserCart = insertCart(2L, 2L, 10L, 2, true);

        // 调用
        List<CartDO> list = cartService.getCartList(1L, asSet(cart.getId(), otherUserCart.getId()));
        // 断言
        assertEquals(1, list.size());
        assertEquals(cart.getId(), list.get(0).getId());
    }

    private CartDO insertCart(Long id, Long userId, Long skuId, Integer count, Boolean selected) {
        CartDO cart = new CartDO().setId(id).setUserId(userId).setSpuId(skuId * 10).setSkuId(skuId)
                .setCount(count).setSelected(selected);
        cartMapper.insert(cart);
        return cart;
    }

}
