package cn.iocoder.yudao.module.mp.service.account;

import cn.iocoder.yudao.framework.common.util.collection.SetUtils;
import cn.iocoder.yudao.framework.mybatis.core.util.MyBatisUtils;
import cn.iocoder.yudao.framework.tenant.config.TenantProperties;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.db.TenantDatabaseInterceptor;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mp.controller.admin.account.vo.MpAccountCreateReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.account.vo.MpAccountUpdateReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.mysql.account.MpAccountMapper;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import jakarta.annotation.Resource;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpQrcodeService;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.result.WxMpQrCodeTicket;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDateTime;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.ACCOUNT_GENERATE_QR_CODE_FAIL;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.ACCOUNT_NOT_EXISTS;
import static cn.iocoder.yudao.module.system.enums.ErrorCodeConstants.USER_USERNAME_EXISTS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpAccountServiceImpl} 的单元测试类
 *
 * 启用了租户拦截器：公众号账号按租户隔离，但账号缓存和 appId 唯一性是跨租户的
 *
 * @author 芋道源码
 */
@Import({MpAccountServiceImpl.class, MpAccountServiceImplTest.TenantConfiguration.class})
public class MpAccountServiceImplTest extends BaseDbUnitTest {

    private static final Long TENANT_ID = 1L;
    private static final Long OTHER_TENANT_ID = 2L;

    @Resource
    private MpAccountServiceImpl accountService;

    @Resource
    private MpAccountMapper mpAccountMapper;

    @Resource
    private TenantLineInnerInterceptor tenantLineInnerInterceptor; // 注入以触发创建：单测开启了懒加载

    @MockitoBean
    private MpServiceFactory mpServiceFactory;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
    }

    @AfterEach
    public void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    public void testCreateAccount_success() {
        // mock 数据（其它租户的账号）
        MpAccountDO otherAccount = insertAccount(OTHER_TENANT_ID, "wx_other");
        // 准备参数
        MpAccountCreateReqVO reqVO = new MpAccountCreateReqVO();
        reqVO.setName("芋道源码").setAccount("yudaoyuanma").setAppId("wx_create")
                .setAppSecret("secret").setToken("token").setAesKey("aesKey").setRemark("备注");

        // 调用
        Long accountId = accountService.createAccount(reqVO);
        // 断言：账号落在当前租户
        MpAccountDO account = mpAccountMapper.selectById(accountId);
        assertEquals(TENANT_ID, account.getTenantId());
        assertEquals("芋道源码", account.getName());
        assertEquals("yudaoyuanma", account.getAccount());
        assertEquals("wx_create", account.getAppId());
        assertEquals("secret", account.getAppSecret());
        assertEquals("token", account.getToken());
        assertEquals("aesKey", account.getAesKey());
        assertEquals("备注", account.getRemark());
        // 断言：缓存跨租户刷新，其它租户的账号也在缓存里
        assertEquals(accountId, accountService.getAccountFromCache("wx_create").getId());
        assertEquals(otherAccount.getId(), accountService.getAccountFromCache("wx_other").getId());
        assertEquals(OTHER_TENANT_ID, accountService.getAccountFromCache("wx_other").getTenantId());
        // 断言：WxMpService 工厂用全部租户的账号重建
        ArgumentCaptor<List<MpAccountDO>> accountsCaptor = ArgumentCaptor.forClass(List.class);
        verify(mpServiceFactory, atLeastOnce()).init(accountsCaptor.capture());
        assertEquals(SetUtils.asSet("wx_create", "wx_other"),
                convertSet(accountsCaptor.getValue(), MpAccountDO::getAppId));
    }

    @Test
    public void testCreateAccount_appIdUsedByOtherTenant() {
        // mock 数据（其它租户已经使用该 appId）
        insertAccount(OTHER_TENANT_ID, "wx_same");
        // 准备参数
        MpAccountCreateReqVO reqVO = new MpAccountCreateReqVO();
        reqVO.setName("芋道源码").setAccount("yudaoyuanma").setAppId("wx_same")
                .setAppSecret("secret").setToken("token");

        // 调用，并断言异常：appId 跨租户唯一，否则回调无法识别公众号。错误码沿用 system 模块的现有返回
        assertServiceException(() -> accountService.createAccount(reqVO), USER_USERNAME_EXISTS);
        // 断言：没有新增账号
        List<MpAccountDO> accounts = TenantUtils.executeIgnore(() -> mpAccountMapper.selectList());
        assertEquals(1, accounts.size());
        assertEquals(OTHER_TENANT_ID, accounts.get(0).getTenantId());
    }

    @Test
    public void testCreateAccount_idIgnored() {
        // 准备参数：更新请求继承创建请求，这里用带 id 的更新请求对象模拟「创建时额外带了 id」
        MpAccountUpdateReqVO reqVO = new MpAccountUpdateReqVO();
        reqVO.setId(9999L);
        reqVO.setName("芋道源码").setAccount("yudaoyuanma").setAppId("wx_with_id")
                .setAppSecret("secret").setToken("token");

        // 调用
        Long accountId = accountService.createAccount(reqVO);
        // 断言：主键由数据库分配，不使用请求里的 id
        assertNotEquals(9999L, accountId);
        assertNull(mpAccountMapper.selectById(9999L));
        assertEquals("wx_with_id", mpAccountMapper.selectById(accountId).getAppId());
    }

    @Test
    public void testUpdateAccount_success() {
        // mock 数据
        MpAccountDO dbAccount = insertAccount(TENANT_ID, "wx_update");
        accountService.initLocalCache();
        // 准备参数：appId 不变，只改名称
        MpAccountUpdateReqVO reqVO = new MpAccountUpdateReqVO();
        reqVO.setId(dbAccount.getId());
        reqVO.setName("新名称").setAccount(dbAccount.getAccount()).setAppId("wx_update")
                .setAppSecret(dbAccount.getAppSecret()).setToken(dbAccount.getToken());

        // 调用
        accountService.updateAccount(reqVO);
        // 断言：appId 与自己相同不算重复，数据库和缓存都更新
        assertEquals("新名称", mpAccountMapper.selectById(dbAccount.getId()).getName());
        assertEquals("新名称", accountService.getAccountFromCache("wx_update").getName());
    }

    @Test
    public void testUpdateAccount_otherTenant() {
        // mock 数据（其它租户的账号）
        MpAccountDO otherAccount = insertAccount(OTHER_TENANT_ID, "wx_other");
        // 准备参数
        MpAccountUpdateReqVO reqVO = new MpAccountUpdateReqVO();
        reqVO.setId(otherAccount.getId());
        reqVO.setName("新名称").setAccount("account").setAppId("wx_other").setAppSecret("secret").setToken("token");

        // 调用，并断言异常
        assertServiceException(() -> accountService.updateAccount(reqVO), ACCOUNT_NOT_EXISTS);
        // 断言：其它租户的账号未被修改
        MpAccountDO account = TenantUtils.execute(OTHER_TENANT_ID, () -> mpAccountMapper.selectById(otherAccount.getId()));
        assertEquals(otherAccount.getName(), account.getName());
    }

    @Test
    public void testDeleteAccount_success() {
        // mock 数据
        MpAccountDO dbAccount = insertAccount(TENANT_ID, "wx_delete");
        accountService.initLocalCache();
        assertNotNull(accountService.getAccountFromCache("wx_delete"));

        // 调用
        accountService.deleteAccount(dbAccount.getId());
        // 断言：账号被删除，缓存里也不再有
        assertNull(mpAccountMapper.selectById(dbAccount.getId()));
        assertNull(accountService.getAccountFromCache("wx_delete"));
    }

    @Test
    public void testGetRequiredAccount_otherTenant() {
        // mock 数据（其它租户的账号）
        MpAccountDO otherAccount = insertAccount(OTHER_TENANT_ID, "wx_other");

        // 调用，并断言异常：按编号取账号带当前租户条件
        assertServiceException(() -> accountService.getRequiredAccount(otherAccount.getId()), ACCOUNT_NOT_EXISTS);
    }

    @Test
    public void testRefreshLocalCache_accountUpdated() {
        // mock 数据（缓存里是旧名称）
        MpAccountDO dbAccount = insertAccount(TENANT_ID, "wx_refresh");
        accountService.initLocalCache();
        // mock 数据（其它节点改了名称，更新时间晚于缓存）
        MpAccountDO updateObj = new MpAccountDO().setId(dbAccount.getId()).setName("其它节点修改");
        updateObj.setUpdateTime(LocalDateTime.now().plusMinutes(1));
        mpAccountMapper.updateById(updateObj);

        // 调用
        accountService.refreshLocalCache();
        // 断言
        assertEquals("其它节点修改", accountService.getAccountFromCache("wx_refresh").getName());
    }

    @Test
    public void testGenerateAccountQrCode_success() throws WxErrorException {
        // mock 数据
        MpAccountDO dbAccount = insertAccount(TENANT_ID, "wx_qr");
        // mock 方法（公众号平台）
        WxMpQrcodeService qrcodeService = mockQrcodeService("wx_qr");
        WxMpQrCodeTicket ticket = new WxMpQrCodeTicket();
        ticket.setTicket("ticket_01");
        when(qrcodeService.qrCodeCreateLastTicket(eq("default"))).thenReturn(ticket);
        when(qrcodeService.qrCodePictureUrl(eq("ticket_01"))).thenReturn("https://mp.weixin.qq.com/qr.png");

        // 调用
        accountService.generateAccountQrCode(dbAccount.getId());
        // 断言
        assertEquals("https://mp.weixin.qq.com/qr.png", mpAccountMapper.selectById(dbAccount.getId()).getQrCodeUrl());
    }

    @Test
    public void testGenerateAccountQrCode_wxError() throws WxErrorException {
        // mock 数据
        MpAccountDO dbAccount = insertAccount(TENANT_ID, "wx_qr");
        // mock 方法（公众号平台报错）
        WxMpQrcodeService qrcodeService = mockQrcodeService("wx_qr");
        when(qrcodeService.qrCodeCreateLastTicket(eq("default")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(48001).errorMsg("api unauthorized").build()));

        // 调用，并断言异常
        assertServiceException(() -> accountService.generateAccountQrCode(dbAccount.getId()),
                ACCOUNT_GENERATE_QR_CODE_FAIL, "api unauthorized");
        // 断言：二维码未被保存
        assertNull(mpAccountMapper.selectById(dbAccount.getId()).getQrCodeUrl());
    }

    private MpAccountDO insertAccount(Long tenantId, String appId) {
        MpAccountDO account = new MpAccountDO().setName("名称-" + appId).setAccount("account-" + appId)
                .setAppId(appId).setAppSecret("secret").setToken("token");
        TenantUtils.execute(tenantId, () -> mpAccountMapper.insert(account));
        return account;
    }

    private WxMpQrcodeService mockQrcodeService(String appId) {
        WxMpService mpService = mock(WxMpService.class);
        WxMpQrcodeService qrcodeService = mock(WxMpQrcodeService.class);
        when(mpServiceFactory.getRequiredMpService(eq(appId))).thenReturn(mpService);
        when(mpService.getQrcodeService()).thenReturn(qrcodeService);
        return qrcodeService;
    }

    /**
     * 给测试用的 MyBatis Plus 拦截器加上租户插件，行为与多租户启用时一致
     */
    @TestConfiguration
    public static class TenantConfiguration {

        @Bean
        public TenantLineInnerInterceptor tenantLineInnerInterceptor(MybatisPlusInterceptor interceptor) {
            TenantLineInnerInterceptor inner = new TenantLineInnerInterceptor(
                    new TenantDatabaseInterceptor(new TenantProperties()));
            MyBatisUtils.addInterceptor(interceptor, inner, 0);
            return inner;
        }

    }

}
