package cn.iocoder.yudao.module.pay.service.app;

import cn.hutool.core.util.RandomUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.pay.controller.admin.app.vo.PayAppPageReqVO;
import cn.iocoder.yudao.module.pay.controller.admin.app.vo.PayAppSaveReqVO;
import cn.iocoder.yudao.module.pay.dal.dataobject.app.PayAppDO;
import cn.iocoder.yudao.module.pay.dal.mysql.app.PayAppMapper;
import cn.iocoder.yudao.module.pay.service.order.PayOrderService;
import cn.iocoder.yudao.module.pay.service.refund.PayRefundService;
import javax.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildBetweenTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.*;
import static cn.iocoder.yudao.module.pay.enums.ErrorCodeConstants.*;
import static java.util.Collections.singleton;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * {@link PayAppServiceImpl} 的单元测试
 *
 * @author aquan
 */
@Import(PayAppServiceImpl.class)
public class PayAppServiceTest extends BaseDbUnitTest {

    @Resource
    private PayAppServiceImpl appService;

    @Resource
    private PayAppMapper appMapper;

    @MockBean
    private PayOrderService orderService;
    @MockBean
    private PayRefundService refundService;

    @Test
    public void testCreateApp_success() {
        // 准备参数
        PayAppSaveReqVO reqVO = randomPojo(PayAppSaveReqVO.class, o ->
                o.setId(Long.MAX_VALUE)
                        .setStatus((RandomUtil.randomEle(CommonStatusEnum.values()).getStatus()))
                        .setOrderNotifyUrl(randomURL())
                        .setRefundNotifyUrl(randomURL()));

        // 调用
        Long appId = appService.createApp(reqVO);
        // 断言：创建时忽略传入的编号
        assertNotNull(appId);
        assertNotEquals(reqVO.getId(), appId);
        PayAppDO app = appMapper.selectById(appId);
        assertPojoEquals(reqVO, app, "id");
    }

    @Test
    public void testUpdateApp_success() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp);
        // 准备参数
        PayAppSaveReqVO reqVO = randomPojo(PayAppSaveReqVO.class, o -> {
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setOrderNotifyUrl(randomURL()).setRefundNotifyUrl(randomURL()).setTransferNotifyUrl(randomURL());
            o.setId(dbApp.getId()); // 设置更新的 ID
        });

        // 调用
        appService.updateApp(reqVO);
        // 断言
        PayAppDO app = appMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, app);
    }

    @Test
    public void testUpdateApp_notExists() {
        // 准备参数
        PayAppSaveReqVO reqVO = randomPojo(PayAppSaveReqVO.class, o ->
                o.setStatus((RandomUtil.randomEle(CommonStatusEnum.values()).getStatus())));

        // 调用，并断言异常
        assertServiceException(() -> appService.updateApp(reqVO), APP_NOT_FOUND);
    }

    @Test
    public void testCreateApp_appKeyExists() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp);
        // 准备参数：使用已存在的应用标识
        PayAppSaveReqVO reqVO = randomPojo(PayAppSaveReqVO.class, o ->
                o.setStatus(CommonStatusEnum.ENABLE.getStatus()).setAppKey(dbApp.getAppKey()));

        // 调用，并断言异常
        assertServiceException(() -> appService.createApp(reqVO), APP_KEY_EXISTS);
        // 断言：没有新增应用
        assertEquals(1, appMapper.selectCount());
    }

    @Test
    public void testUpdateApp_appKeyExists() {
        // mock 数据（两个应用）
        PayAppDO dbApp01 = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp01);
        PayAppDO dbApp02 = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp02);
        // 准备参数：把应用 02 的应用标识，改成应用 01 的
        PayAppSaveReqVO reqVO = randomPojo(PayAppSaveReqVO.class, o -> {
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setAppKey(dbApp01.getAppKey());
            o.setId(dbApp02.getId());
        });

        // 调用，并断言异常
        assertServiceException(() -> appService.updateApp(reqVO), APP_KEY_EXISTS);
        // 断言：应用 02 的应用标识未变化
        assertEquals(dbApp02.getAppKey(), appMapper.selectById(dbApp02.getId()).getAppKey());
    }

    @Test
    public void testUpdateApp_appKeyNotChanged() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp);
        // 准备参数：应用标识保持不变，只修改应用名
        PayAppSaveReqVO reqVO = randomPojo(PayAppSaveReqVO.class, o -> {
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setAppKey(dbApp.getAppKey()).setName("新的应用名");
            o.setId(dbApp.getId());
        });

        // 调用
        appService.updateApp(reqVO);
        // 断言：自己的应用标识不算重复，更新成功
        PayAppDO app = appMapper.selectById(dbApp.getId());
        assertEquals("新的应用名", app.getName());
        assertEquals(dbApp.getAppKey(), app.getAppKey());
    }

    @Test
    public void testUpdateAppStatus() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class, o ->
                o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        appMapper.insert(dbApp);
        // 准备参数
        Long id = dbApp.getId();
        Integer status = CommonStatusEnum.ENABLE.getStatus();

        // 调用
        appService.updateAppStatus(id, status);
        // 断言
        PayAppDO app = appMapper.selectById(id); // 获取最新的
        assertEquals(status, app.getStatus());
    }

    @Test
    public void testDeleteApp_success() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp);
        // 准备参数
        Long id = dbApp.getId();

        // 调用
        appService.deleteApp(id);
        // 断言
        assertNull(appMapper.selectById(id));
    }

    @Test
    public void testDeleteApp_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> appService.deleteApp(id), APP_NOT_FOUND);
    }

    @Test
    public void testDeleteApp_existOrder() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp);
        // 准备参数
        Long id = dbApp.getId();
        // mock 方法（应用下存在订单）
        when(orderService.getOrderCountByAppId(eq(id))).thenReturn(10L);

        // 调用，并断言异常
        assertServiceException(() -> appService.deleteApp(id), APP_EXIST_ORDER_CANT_DELETE);
        // 断言：应用未被删除
        assertNotNull(appMapper.selectById(id));
    }

    @Test
    public void testDeleteApp_existRefund() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp);
        // 准备参数
        Long id = dbApp.getId();
        // mock 方法（应用下存在退款单）
        when(refundService.getRefundCountByAppId(eq(id))).thenReturn(10L);

        // 调用，并断言异常
        assertServiceException(() -> appService.deleteApp(id), APP_EXIST_REFUND_CANT_DELETE);
        // 断言：应用未被删除
        assertNotNull(appMapper.selectById(id));
    }

    @Test
    public void testGetApp() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp);
        // 准备参数
        Long id = dbApp.getId();

        // 调用
        PayAppDO app = appService.getApp(id);
        // 断言
        assertPojoEquals(app, dbApp);
    }

    @Test
    public void testGetAppMap() {
        // mock 数据
        PayAppDO dbApp01 = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp01);
        PayAppDO dbApp02 = randomPojo(PayAppDO.class);
        appMapper.insert(dbApp02);
        // 准备参数
        Long id = dbApp01.getId();

        // 调用
        Map<Long, PayAppDO> appMap = appService.getAppMap(singleton(id));
        // 断言
        assertEquals(1, appMap.size());
        assertPojoEquals(dbApp01, appMap.get(id));
    }

    @Test
    public void testGetAppPage() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class, o -> { // 等会查询到
            o.setName("灿灿姐的杂货铺");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
            o.setCreateTime(buildTime(2021,11,20));
        });
        appMapper.insert(dbApp);
        // 测试 name 不匹配
        appMapper.insert(cloneIgnoreId(dbApp, o -> o.setName("敏敏姐的杂货铺")));
        // 测试 status 不匹配
        appMapper.insert(cloneIgnoreId(dbApp, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 测试 createTime 不匹配
        appMapper.insert(cloneIgnoreId(dbApp, o -> o.setCreateTime(buildTime(2021,12,21))));
        // 准备参数
        PayAppPageReqVO reqVO = new PayAppPageReqVO();
        reqVO.setName("灿灿姐的杂货铺");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());
        reqVO.setCreateTime(buildBetweenTime(2021, 11, 19, 2021, 11, 21));

        // 调用
        PageResult<PayAppDO> pageResult = appService.getAppPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbApp, pageResult.getList().get(0));
    }

    @Test
    public void testValidatePayApp_success() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class,
                o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        appMapper.insert(dbApp);
        // 准备参数
        Long id = dbApp.getId();

        // 调用
        PayAppDO app = appService.validatePayApp(id);
        // 断言
        assertPojoEquals(app, dbApp);
    }

    @Test
    public void testValidatePayApp_notFound() {
        // 调用，并断言异常
        assertServiceException(() -> appService.validatePayApp(randomLongId()), APP_NOT_FOUND);
    }

    @Test
    public void testValidatePayApp_disable() {
        // mock 数据
        PayAppDO dbApp = randomPojo(PayAppDO.class,
                o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus()));
        appMapper.insert(dbApp);
        // 准备参数
        Long id = dbApp.getId();

        // 调用，并断言异常
        assertServiceException(() -> appService.validatePayApp(id), APP_IS_DISABLE);
    }

}
