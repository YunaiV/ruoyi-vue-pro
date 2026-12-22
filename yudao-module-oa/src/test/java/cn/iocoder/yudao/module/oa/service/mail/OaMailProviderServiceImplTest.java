package cn.iocoder.yudao.module.oa.service.mail;

import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.oa.controller.admin.mail.vo.provider.OaMailProviderSaveReqVO;
import cn.iocoder.yudao.module.oa.dal.dataobject.mail.OaMailProviderDO;
import cn.iocoder.yudao.module.oa.dal.mysql.mail.OaMailProviderMapper;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.oa.enums.ErrorCodeConstants.MAIL_PROVIDER_IN_USE;
import static cn.iocoder.yudao.module.oa.enums.ErrorCodeConstants.MAIL_PROVIDER_NOT_EXISTS;
import static org.mockito.Mockito.*;

/**
 * {@link OaMailProviderServiceImpl} 的单元测试类
 *
 * H2 的 json 列会把 {@code setString} 写入的值存成 JSON 字符串，{@code Jackson3TypeHandler} 读回时无法还原连接配置，
 * 所以 Mapper 改用 Mock，断言删除前的校验与对 Mapper 的调用。
 *
 * @author 芋道源码
 */
public class OaMailProviderServiceImplTest extends BaseMockitoUnitTest {

    @InjectMocks
    private OaMailProviderServiceImpl mailProviderService;

    @Mock
    private OaMailProviderMapper mailProviderMapper;
    @Mock
    private OaMailAccountService mailAccountService;

    @Test
    public void testDeleteMailProvider_notExists() {
        // 准备参数
        Long id = 1L;

        // 调用，并断言异常
        assertServiceException(() -> mailProviderService.deleteMailProvider(id), MAIL_PROVIDER_NOT_EXISTS);
        // 断言：不查引用，也不删除
        verifyNoInteractions(mailAccountService);
        verify(mailProviderMapper, never()).deleteById(anyLong());
    }

    @Test
    public void testDeleteMailProvider_inUse() {
        // 准备参数
        Long id = 1L;
        // mock 方法（配置存在，且恰好被 1 个账号引用）
        when(mailProviderMapper.selectById(eq(id))).thenReturn(new OaMailProviderDO().setId(id));
        when(mailAccountService.getMailAccountCountByProviderId(eq(id))).thenReturn(1L);

        // 调用，并断言异常
        assertServiceException(() -> mailProviderService.deleteMailProvider(id), MAIL_PROVIDER_IN_USE);
        // 断言：配置未被删除
        verify(mailProviderMapper, never()).deleteById(anyLong());
    }

    @Test
    public void testDeleteMailProvider_success() {
        // 准备参数
        Long id = 1L;
        // mock 方法（配置存在，且未被账号引用）
        when(mailProviderMapper.selectById(eq(id))).thenReturn(new OaMailProviderDO().setId(id));
        when(mailAccountService.getMailAccountCountByProviderId(eq(id))).thenReturn(0L);

        // 调用
        mailProviderService.deleteMailProvider(id);
        // 断言
        verify(mailProviderMapper).deleteById(eq(id));
    }

    @Test
    public void testUpdateMailProvider_notExists() {
        // 准备参数
        OaMailProviderSaveReqVO reqVO = new OaMailProviderSaveReqVO().setId(1L).setName("企业邮箱").setStatus(0);

        // 调用，并断言异常
        assertServiceException(() -> mailProviderService.updateMailProvider(reqVO), MAIL_PROVIDER_NOT_EXISTS);
        // 断言：不写库
        verify(mailProviderMapper, never()).updateById(any(OaMailProviderDO.class));
    }

}
