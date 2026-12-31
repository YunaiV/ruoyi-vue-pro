package cn.iocoder.yudao.module.report.service.ureport2;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbAndRedisUnitTest;
import cn.iocoder.yudao.module.report.controller.admin.ureport2.vo.UReport2FileSaveReqVO;
import cn.iocoder.yudao.module.report.dal.mysql.ureport2.UReport2FileMapper;
import cn.iocoder.yudao.module.report.dal.redis.ureport2.UReport2FileVersionRedisDAO;
import cn.iocoder.yudao.module.report.framework.ureport2.core.cache.UReport2ReportDefinitionCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;

import javax.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.boot.test.mock.mockito.SpyBean;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * {@link UReport2FileServiceImpl} 在关闭 UReport2（ureport.enabled=false）时的单元测试类
 *
 * 此时 UReport2Configuration 不生效，没有 {@link UReport2ReportDefinitionCache} Bean，Service 仍然可以创建，并正常删除模板
 *
 * @author 芋道源码
 */
@Import({UReport2FileServiceImpl.class, UReport2FileVersionRedisDAO.class,
        UReport2FileServiceImplTest.TenantTestConfiguration.class})
public class UReport2FileServiceImplWithoutCacheTest extends BaseDbAndRedisUnitTest {

    /**
     * 租户编号
     */
    private static final Long TENANT_ID = 2L;
    /**
     * 报表文件名
     */
    private static final String NAME = "demo.ureport.xml";
    /**
     * 本测试写入的版本号 Redis key，格式为 report:ureport2_file_version:{tenantId}:{file}
     */
    private static final String VERSION_KEY = "report:ureport2_file_version:" + TENANT_ID + ":db:" + NAME;

    @Resource
    private ApplicationContext applicationContext;

    @Resource
    private UReport2FileServiceImpl ureport2FileService;

    @Resource
    private UReport2FileMapper ureport2FileMapper;

    /**
     * 真实读写 Redis；包装为 Spy，用于核对发布次数
     */
    @SpyBean
    private UReport2FileVersionRedisDAO ureport2FileVersionRedisDAO;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @BeforeEach
    public void setUp() {
        TenantContextHolder.setTenantId(TENANT_ID);
        // 清理版本号：jedis-mock 的数据在共用 Redis 的用例之间保留
        stringRedisTemplate.delete(VERSION_KEY);
    }

    @AfterEach
    public void tearDown() {
        stringRedisTemplate.delete(VERSION_KEY);
        TenantContextHolder.clear();
    }

    @Test
    public void testDeleteFile_withoutReportDefinitionCache() {
        // 准备参数：确认容器中没有模板缓存 Bean
        assertNull(applicationContext.getBeanProvider(UReport2ReportDefinitionCache.class).getIfAvailable());

        // mock 数据
        String savedVersion = ureport2FileService.saveFile(new UReport2FileSaveReqVO().setName(NAME).setContent("<ureport>v1</ureport>"));
        Long id = ureport2FileMapper.selectByName(NAME).getId();
        assertNotNull(id);

        // 调用
        ureport2FileService.deleteFile(id);
        // 断言：正常删除，保存、删除各发布一次版本号
        assertNull(ureport2FileMapper.selectById(id));
        verify(ureport2FileVersionRedisDAO, times(2)).refresh(eq(TENANT_ID), eq("db:" + NAME));
        // 断言：Redis 中的版本号已替换为删除时发布的新版本号
        String version = stringRedisTemplate.opsForValue().get(VERSION_KEY);
        assertNotNull(version);
        assertNotEquals(savedVersion, version);
    }

}
