package cn.iocoder.yudao.module.member.service.address;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.member.controller.app.address.vo.AppAddressSaveReqVO;
import cn.iocoder.yudao.module.member.dal.dataobject.address.MemberAddressDO;
import cn.iocoder.yudao.module.member.dal.mysql.address.MemberAddressMapper;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import jakarta.annotation.Resource;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.member.enums.ErrorCodeConstants.ADDRESS_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link AddressServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(AddressServiceImpl.class)
public class MemberAddressServiceImplTest extends BaseDbUnitTest {

    @Resource
    private AddressServiceImpl addressService;

    @Resource
    private MemberAddressMapper addressMapper;

    @Test
    public void testCreateAddress_success() {
        // 准备参数（带上编号，创建时不使用）
        AppAddressSaveReqVO reqVO = randomPojo(AppAddressSaveReqVO.class, o -> o.setId(Long.MAX_VALUE));

        // 调用
        Long addressId = addressService.createAddress(randomLongId(), reqVO);
        // 断言
        assertNotNull(addressId);
        assertNotEquals(reqVO.getId(), addressId);
        MemberAddressDO address = addressMapper.selectById(addressId);
        assertPojoEquals(reqVO, address, "id");
    }

    @Test
    public void testUpdateAddress_success() {
        // mock 数据
        MemberAddressDO dbAddress = randomPojo(MemberAddressDO.class);
        addressMapper.insert(dbAddress);// @Sql: 先插入出一条存在的数据
        // 准备参数
        AppAddressSaveReqVO reqVO = randomPojo(AppAddressSaveReqVO.class, o -> {
            o.setId(dbAddress.getId()); // 设置更新的 ID
        });

        // 调用
        addressService.updateAddress(dbAddress.getUserId(), reqVO);
        // 断言
        MemberAddressDO address = addressMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, address);
    }

    @Test
    public void testUpdateAddress_notExists() {
        // 准备参数
        AppAddressSaveReqVO reqVO = randomPojo(AppAddressSaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> addressService.updateAddress(randomLongId(), reqVO), ADDRESS_NOT_EXISTS);
    }

    @Test
    public void testDeleteAddress_success() {
        // mock 数据
        MemberAddressDO dbAddress = randomPojo(MemberAddressDO.class);
        addressMapper.insert(dbAddress);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbAddress.getId();

        // 调用
        addressService.deleteAddress(dbAddress.getUserId(), id);
        // 断言：数据已经被删除
        assertNull(addressMapper.selectById(id));
    }

    @Test
    public void testDeleteAddress_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> addressService.deleteAddress(randomLongId(), id), ADDRESS_NOT_EXISTS);
    }

    @Test
    public void testCreateAddress_defaultStatus() {
        // mock 数据（当前用户：一个默认地址、一个非默认地址；另一个用户：一个默认地址）
        Long userId = randomLongId();
        MemberAddressDO defaultAddress = insertAddress(userId, true);
        MemberAddressDO normalAddress = insertAddress(userId, false);
        MemberAddressDO otherUserAddress = insertAddress(userId + 1, true);
        // 准备参数
        AppAddressSaveReqVO reqVO = randomPojo(AppAddressSaveReqVO.class, o -> o.setDefaultStatus(true));

        // 调用
        Long addressId = addressService.createAddress(userId, reqVO);
        // 断言：新地址是默认地址，原来的默认地址改成非默认
        assertTrue(addressMapper.selectById(addressId).getDefaultStatus());
        assertFalse(addressMapper.selectById(defaultAddress.getId()).getDefaultStatus());
        assertFalse(addressMapper.selectById(normalAddress.getId()).getDefaultStatus());
        assertEquals(addressId, addressService.getDefaultUserAddress(userId).getId());
        // 断言：其它用户的默认地址不受影响
        assertTrue(addressMapper.selectById(otherUserAddress.getId()).getDefaultStatus());
    }

    @Test
    public void testUpdateAddress_defaultStatus() {
        // mock 数据（当前用户：一个默认地址、一个非默认地址；另一个用户：一个默认地址）
        Long userId = randomLongId();
        MemberAddressDO defaultAddress = insertAddress(userId, true);
        MemberAddressDO normalAddress = insertAddress(userId, false);
        MemberAddressDO otherUserAddress = insertAddress(userId + 1, true);
        // 准备参数（把非默认地址改成默认）
        AppAddressSaveReqVO reqVO = randomPojo(AppAddressSaveReqVO.class, o -> {
            o.setId(normalAddress.getId());
            o.setDefaultStatus(true);
        });

        // 调用
        addressService.updateAddress(userId, reqVO);
        // 断言：默认地址换成了它
        assertTrue(addressMapper.selectById(normalAddress.getId()).getDefaultStatus());
        assertFalse(addressMapper.selectById(defaultAddress.getId()).getDefaultStatus());
        // 断言：其它用户的默认地址不受影响
        assertTrue(addressMapper.selectById(otherUserAddress.getId()).getDefaultStatus());
    }

    @Test
    public void testUpdateAddress_otherUser() {
        // mock 数据
        MemberAddressDO dbAddress = insertAddress(randomLongId(), false);
        // 准备参数（另一个用户，拿着别人的地址编号）
        Long otherUserId = dbAddress.getUserId() + 1;
        AppAddressSaveReqVO reqVO = randomPojo(AppAddressSaveReqVO.class, o -> o.setId(dbAddress.getId()));

        // 调用，并断言异常
        assertServiceException(() -> addressService.updateAddress(otherUserId, reqVO), ADDRESS_NOT_EXISTS);
        // 断言：地址没有被修改
        MemberAddressDO address = addressMapper.selectById(dbAddress.getId());
        assertEquals(dbAddress.getUserId(), address.getUserId());
        assertEquals(dbAddress.getName(), address.getName());
        assertEquals(dbAddress.getDetailAddress(), address.getDetailAddress());
    }

    @Test
    public void testDeleteAddress_otherUser() {
        // mock 数据
        MemberAddressDO dbAddress = insertAddress(randomLongId(), false);
        // 准备参数（另一个用户，拿着别人的地址编号）
        Long otherUserId = dbAddress.getUserId() + 1;

        // 调用，并断言异常
        assertServiceException(() -> addressService.deleteAddress(otherUserId, dbAddress.getId()), ADDRESS_NOT_EXISTS);
        // 断言：地址没有被删除
        assertNotNull(addressMapper.selectById(dbAddress.getId()));
    }

    @Test
    public void testGetAddress_otherUser() {
        // mock 数据
        MemberAddressDO dbAddress = insertAddress(randomLongId(), false);

        // 调用
        MemberAddressDO address = addressService.getAddress(dbAddress.getUserId(), dbAddress.getId());
        MemberAddressDO otherUserAddress = addressService.getAddress(dbAddress.getUserId() + 1, dbAddress.getId());
        // 断言：自己能查到，别的用户查不到
        assertNotNull(address);
        assertNull(otherUserAddress);
    }

    // ========== 私有方法 ==========

    private MemberAddressDO insertAddress(Long userId, Boolean defaultStatus) {
        MemberAddressDO address = randomPojo(MemberAddressDO.class,
                o -> o.setUserId(userId).setDefaultStatus(defaultStatus));
        addressMapper.insert(address);
        return address;
    }

}
