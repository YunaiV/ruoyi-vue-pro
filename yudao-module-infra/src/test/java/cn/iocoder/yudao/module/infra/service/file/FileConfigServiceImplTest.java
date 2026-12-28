package cn.iocoder.yudao.module.infra.service.file;

import cn.hutool.core.date.DatePattern;
import cn.hutool.core.date.LocalDateTimeUtil;
import cn.hutool.core.map.MapUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.config.FileConfigPageReqVO;
import cn.iocoder.yudao.module.infra.controller.admin.file.vo.config.FileConfigSaveReqVO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileConfigDO;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileConfigMapper;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClientConfig;
import cn.iocoder.yudao.module.infra.framework.file.core.client.FileClientFactory;
import cn.iocoder.yudao.module.infra.framework.file.core.client.local.LocalFileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.local.LocalFileClientConfig;
import cn.iocoder.yudao.module.infra.framework.file.core.client.s3.S3FileClientConfig;
import cn.iocoder.yudao.module.infra.framework.file.core.enums.FileStorageEnum;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.Data;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.stream.IntStream;

import static cn.hutool.core.util.RandomUtil.randomEle;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.buildTime;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_DELETE_FAIL_MASTER;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_NOT_EXISTS;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_REBUILD_NOT_SUPPORTED;
import static cn.iocoder.yudao.module.infra.enums.ErrorCodeConstants.FILE_CONFIG_STORAGE_INVALID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * {@link FileConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(FileConfigServiceImpl.class)
public class FileConfigServiceImplTest extends BaseDbUnitTest {

    @Resource
    private FileConfigServiceImpl fileConfigService;

    @Resource
    private FileConfigMapper fileConfigMapper;
    @Resource
    private FileMapper fileMapper;

    @MockitoBean
    private Validator validator;
    @MockitoBean
    private FileClientFactory fileClientFactory;

    @Test
    public void testCreateFileConfig_success() {
        // 准备参数
        Map<String, Object> config = MapUtil.<String, Object>builder().put("basePath", "/yunai")
                .put("domain", "https://www.iocoder.cn").build();
        FileConfigSaveReqVO reqVO = randomPojo(FileConfigSaveReqVO.class,
                o -> o.setStorage(FileStorageEnum.LOCAL.getStorage()).setConfig(config))
                .setId(null); // 避免 id 被赋值

        // 调用
        Long fileConfigId = fileConfigService.createFileConfig(reqVO);
        // 断言
        assertNotNull(fileConfigId);
        // 校验记录的属性是否正确
        FileConfigDO fileConfig = fileConfigMapper.selectById(fileConfigId);
        assertPojoEquals(reqVO, fileConfig, "id", "config");
        assertFalse(fileConfig.getMaster());
        assertEquals("/yunai", ((LocalFileClientConfig) fileConfig.getConfig()).getBasePath());
        assertEquals("https://www.iocoder.cn", ((LocalFileClientConfig) fileConfig.getConfig()).getDomain());
        // 验证 cache
        assertNull(fileConfigService.getClientCache().getIfPresent(fileConfigId));
    }

    @Test
    public void testUpdateFileConfig_rebuildS3FileUrls() {
        S3FileClientConfig old = new S3FileClientConfig().setEndpoint("https://old.example.com").setBucket("old");
        FileConfigDO config = randomPojo(FileConfigDO.class, o -> o.setId(null)
                .setStorage(FileStorageEnum.S3.getStorage()).setConfig(old));
        fileConfigMapper.insert(config);
        String path = "dir/a b%+中文.jpg";
        FileDO file = new FileDO().setConfigId(config.getId()).setPath(path).setSize(1L)
                .setUrl("https://old.example.com/old/obsolete?signature=expired");
        // 跨过首批 500 条，验证游标能处理下一批文件
        fileMapper.insertBatch(IntStream.range(0, 500).mapToObj(i -> new FileDO().setConfigId(config.getId())
                .setPath("dir/" + i).setUrl("https://old.example.com/old/dir/" + i).setSize(1L)).toList());
        fileMapper.insert(file);
        FileDO other = new FileDO().setConfigId(config.getId() + 1).setPath(path).setSize(1L).setUrl(file.getUrl());
        fileMapper.insert(other);

        FileConfigSaveReqVO req = new FileConfigSaveReqVO().setId(config.getId()).setName("S3")
                .setStorage(FileStorageEnum.S3.getStorage()).setConfig(Map.of(
                        "endpoint", "https://new.example.com", "bucket", "new",
                        "enablePathStyleAccess", true, "enablePublicAccess", true,
                        "accessKey", "test", "accessSecret", "test"));
        fileConfigService.updateFileConfig(req);
        FileDO updated = fileMapper.selectById(file.getId());
        assertEquals("https://new.example.com/new/dir/a%20b%25+%E4%B8%AD%E6%96%87.jpg", updated.getUrl());
        assertEquals(path, updated.getPath());
        assertEquals("https://new.example.com/new/dir/0",
                fileMapper.selectLatestByConfigIdAndPath(config.getId(), "dir/0").getUrl());
        assertEquals(other.getUrl(), fileMapper.selectById(other.getId()).getUrl());

        // 已迁移的旧数据可以显式重建，普通备注修改不改写地址
        fileMapper.updateById(new FileDO().setId(file.getId()).setUrl(file.getUrl()));
        fileConfigService.updateFileConfig(req.setRemark("remark"));
        assertEquals(file.getUrl(), fileMapper.selectById(file.getId()).getUrl());
        assertEquals(1L, fileConfigService.rebuildFileUrls(config.getId()));
        assertEquals(0L, fileConfigService.rebuildFileUrls(config.getId()));
        assertEquals(updated.getUrl(), fileMapper.selectById(file.getId()).getUrl());
    }

    @Test
    public void testRebuildFileUrls_invalidConfig() {
        assertServiceException(() -> fileConfigService.rebuildFileUrls(randomLongId()), FILE_CONFIG_NOT_EXISTS);
        FileConfigDO local = randomPojo(FileConfigDO.class, o -> o.setStorage(FileStorageEnum.LOCAL.getStorage())
                .setConfig(new LocalFileClientConfig().setBasePath("/yunai").setDomain("https://www.iocoder.cn")));
        fileConfigMapper.insert(local);
        assertServiceException(() -> fileConfigService.rebuildFileUrls(local.getId()), FILE_CONFIG_REBUILD_NOT_SUPPORTED);
    }

    @Test
    public void testUpdateFileConfig_success() {
        // mock 数据
        FileConfigDO dbFileConfig = randomPojo(FileConfigDO.class, o -> o.setStorage(FileStorageEnum.LOCAL.getStorage())
                .setConfig(new LocalFileClientConfig().setBasePath("/yunai").setDomain("https://www.iocoder.cn")));
        fileConfigMapper.insert(dbFileConfig);// @Sql: 先插入出一条存在的数据
        // 准备参数
        FileConfigSaveReqVO reqVO = randomPojo(FileConfigSaveReqVO.class, o -> {
            o.setId(dbFileConfig.getId()); // 设置更新的 ID
            o.setStorage(FileStorageEnum.LOCAL.getStorage());
            Map<String, Object> config = MapUtil.<String, Object>builder().put("basePath", "/yunai2")
                    .put("domain", "https://doc.iocoder.cn").build();
            o.setConfig(config);
        });

        // 调用
        fileConfigService.updateFileConfig(reqVO);
        // 断言
        FileConfigDO fileConfig = fileConfigMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, fileConfig, "config");
        assertEquals("/yunai2", ((LocalFileClientConfig) fileConfig.getConfig()).getBasePath());
        assertEquals("https://doc.iocoder.cn", ((LocalFileClientConfig) fileConfig.getConfig()).getDomain());
        // 验证 cache
        assertNull(fileConfigService.getClientCache().getIfPresent(fileConfig.getId()));
    }

    @Test
    public void testUpdateFileConfig_storageNotChanged() {
        // mock 数据
        FileConfigDO dbFileConfig = randomPojo(FileConfigDO.class, o -> o.setStorage(FileStorageEnum.LOCAL.getStorage())
                .setConfig(new LocalFileClientConfig().setBasePath("/yunai").setDomain("https://www.iocoder.cn")));
        fileConfigMapper.insert(dbFileConfig);
        // 准备参数（请求里的存储器与原配置不同）
        FileConfigSaveReqVO reqVO = randomPojo(FileConfigSaveReqVO.class, o -> o.setId(dbFileConfig.getId())
                .setStorage(FileStorageEnum.DB.getStorage())
                .setConfig(MapUtil.<String, Object>builder().put("basePath", "/yunai2")
                        .put("domain", "https://doc.iocoder.cn").build()));

        // 调用
        fileConfigService.updateFileConfig(reqVO);
        // 断言：存储器沿用原值，配置按原存储器解析
        FileConfigDO fileConfig = fileConfigMapper.selectById(reqVO.getId());
        assertEquals(FileStorageEnum.LOCAL.getStorage(), fileConfig.getStorage());
        assertEquals("/yunai2", ((LocalFileClientConfig) fileConfig.getConfig()).getBasePath());
        assertEquals(reqVO.getName(), fileConfig.getName());
    }

    @Test
    public void testUpdateFileConfig_storageInvalid() {
        // mock 数据（历史数据：残留不合法的存储器）
        FileConfigDO dbFileConfig = randomPojo(FileConfigDO.class, o -> o.setStorage(99)
                .setConfig(new LocalFileClientConfig().setBasePath("/yunai").setDomain("https://www.iocoder.cn")));
        fileConfigMapper.insert(dbFileConfig);
        // 准备参数
        FileConfigSaveReqVO reqVO = randomPojo(FileConfigSaveReqVO.class, o -> o.setId(dbFileConfig.getId())
                .setStorage(FileStorageEnum.LOCAL.getStorage())
                .setConfig(MapUtil.<String, Object>builder().put("basePath", "/yunai2")
                        .put("domain", "https://doc.iocoder.cn").build()));

        // 调用，并断言异常
        assertServiceException(() -> fileConfigService.updateFileConfig(reqVO), FILE_CONFIG_STORAGE_INVALID, 99);
        // 断言：数据未被修改
        FileConfigDO fileConfig = fileConfigMapper.selectById(dbFileConfig.getId());
        assertEquals(99, fileConfig.getStorage());
        assertEquals(dbFileConfig.getName(), fileConfig.getName());
        assertEquals("/yunai", ((LocalFileClientConfig) fileConfig.getConfig()).getBasePath());
    }

    @Test
    public void testUpdateFileConfig_notExists() {
        // 准备参数
        FileConfigSaveReqVO reqVO = randomPojo(FileConfigSaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> fileConfigService.updateFileConfig(reqVO), FILE_CONFIG_NOT_EXISTS);
    }

    @Test
    public void testUpdateFileConfigMaster_success() {
        // mock 数据
        FileConfigDO dbFileConfig = randomFileConfigDO().setMaster(false);
        fileConfigMapper.insert(dbFileConfig);// @Sql: 先插入出一条存在的数据
        FileConfigDO masterFileConfig = randomFileConfigDO().setMaster(true);
        fileConfigMapper.insert(masterFileConfig);// @Sql: 先插入出一条存在的数据

        // 调用
        fileConfigService.updateFileConfigMaster(dbFileConfig.getId());
        // 断言
        assertTrue(fileConfigMapper.selectById(dbFileConfig.getId()).getMaster());
        assertFalse(fileConfigMapper.selectById(masterFileConfig.getId()).getMaster());
        // 验证 cache
        assertNull(fileConfigService.getClientCache().getIfPresent(0L));
    }

    @Test
    public void testUpdateFileConfigMaster_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> fileConfigService.updateFileConfigMaster(randomLongId()), FILE_CONFIG_NOT_EXISTS);
    }

    @Test
    public void testDeleteFileConfig_success() {
        // mock 数据
        FileConfigDO dbFileConfig = randomFileConfigDO().setMaster(false);
        fileConfigMapper.insert(dbFileConfig);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbFileConfig.getId();

        // 调用
        fileConfigService.deleteFileConfig(id);
        // 断言
        assertNull(fileConfigMapper.selectById(id));
        // 验证 cache
        assertNull(fileConfigService.getClientCache().getIfPresent(id));
    }

    @Test
    public void testDeleteFileConfig_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> fileConfigService.deleteFileConfig(id), FILE_CONFIG_NOT_EXISTS);
    }

    @Test
    public void testDeleteFileConfig_master() {
        // mock 数据
        FileConfigDO dbFileConfig = randomFileConfigDO().setMaster(true);
        fileConfigMapper.insert(dbFileConfig);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbFileConfig.getId();

        // 调用，并断言异常
        assertServiceException(() -> fileConfigService.deleteFileConfig(id), FILE_CONFIG_DELETE_FAIL_MASTER);
    }

    @Test
    public void testGetFileConfigPage() {
        // mock 数据
        FileConfigDO dbFileConfig = randomFileConfigDO().setName("芋道源码")
                .setStorage(FileStorageEnum.LOCAL.getStorage());
        dbFileConfig.setCreateTime(LocalDateTimeUtil.parse("2020-01-23", DatePattern.NORM_DATE_PATTERN));// 等会查询到
        fileConfigMapper.insert(dbFileConfig);
        // 测试 name 不匹配
        fileConfigMapper.insert(BeanUtils.toBean(dbFileConfig, FileConfigDO.class, copy -> copy.setId(null).setName("源码")));
        // 测试 storage 不匹配
        fileConfigMapper.insert(BeanUtils.toBean(dbFileConfig, FileConfigDO.class, copy -> copy.setId(null).setStorage(FileStorageEnum.DB.getStorage())));
        // 测试 createTime 不匹配
        fileConfigMapper.insert(BeanUtils.toBean(dbFileConfig, FileConfigDO.class, copy -> copy.setId(null)
                .setCreateTime(LocalDateTimeUtil.parse("2020-11-23", DatePattern.NORM_DATE_PATTERN))));
        // 准备参数
        FileConfigPageReqVO reqVO = new FileConfigPageReqVO();
        reqVO.setName("芋道");
        reqVO.setStorage(FileStorageEnum.LOCAL.getStorage());
        reqVO.setCreateTime((new LocalDateTime[]{buildTime(2020, 1, 1),
                buildTime(2020, 1, 24)}));

        // 调用
        PageResult<FileConfigDO> pageResult = fileConfigService.getFileConfigPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbFileConfig, pageResult.getList().get(0));
    }

    @Test
    public void testTestFileConfig() throws Exception {
        // mock 数据
        FileConfigDO dbFileConfig = randomFileConfigDO().setMaster(false);
        fileConfigMapper.insert(dbFileConfig);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbFileConfig.getId();
        // mock 方法（client）
        FileClient fileClient = mock(FileClient.class);
        when(fileClientFactory.getFileClient(eq(id))).thenReturn(fileClient);
        when(fileClient.upload(any(), any(), any())).thenReturn("https://www.iocoder.cn");

        // 调用，并断言
        assertEquals("https://www.iocoder.cn", fileConfigService.testFileConfig(id));
    }

    @Test
    public void testGetFileConfig() {
        // mock 数据
        FileConfigDO dbFileConfig = randomFileConfigDO().setMaster(false);
        fileConfigMapper.insert(dbFileConfig);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbFileConfig.getId();

        // 调用，并断言
        assertPojoEquals(dbFileConfig, fileConfigService.getFileConfig(id));
    }

    @Test
    public void testGetFileClient() {
        // mock 数据
        FileConfigDO fileConfig = randomFileConfigDO().setMaster(false);
        fileConfigMapper.insert(fileConfig);
        // 准备参数
        Long id = fileConfig.getId();
        // mock 方法（client）
        FileClient fileClient = new LocalFileClient(id, new LocalFileClientConfig());
        when(fileClientFactory.getFileClient(eq(id))).thenReturn(fileClient);

        // 调用，并断言
        assertSame(fileClient, fileConfigService.getFileClient(id));
        // 断言缓存
        verify(fileClientFactory).createOrUpdateFileClient(eq(id), eq(fileConfig.getStorage()),
                eq(fileConfig.getConfig()));
    }

    @Test
    public void testGetMasterFileClient() {
        // mock 数据
        FileConfigDO fileConfig = randomFileConfigDO().setMaster(true);
        fileConfigMapper.insert(fileConfig);
        // 准备参数
        Long id = fileConfig.getId();
        // mock 方法（client）
        FileClient fileClient = new LocalFileClient(id, new LocalFileClientConfig());
        when(fileClientFactory.getFileClient(eq(fileConfig.getId()))).thenReturn(fileClient);

        // 调用，并断言
        assertSame(fileClient, fileConfigService.getMasterFileClient());
        // 断言缓存
        verify(fileClientFactory).createOrUpdateFileClient(eq(fileConfig.getId()), eq(fileConfig.getStorage()),
                eq(fileConfig.getConfig()));
    }

    @Test
    public void testFileConfigTypeHandler_currentAndLegacyTypes() throws Exception {
        // 准备参数
        FileConfigDO.FileClientConfigTypeHandler handler = new FileConfigDO.FileClientConfigTypeHandler(FileClientConfig.class);
        for (FileStorageEnum storage : FileStorageEnum.values()) {
            FileClientConfig config = storage.getConfigClass().getDeclaredConstructor().newInstance();
            // 调用
            String json = handler.toJson(config);
            Object parsedConfig = handler.parse(json);
            String legacyJson = json.replace(config.getClass().getName(), "legacy.package." + config.getClass().getSimpleName());
            Object legacyConfig = handler.parse(legacyJson);
            // 断言
            assertEquals(config.getClass().getName(), JsonUtils.parseObject(json, "@class", String.class));
            assertEquals(config.getClass(), parsedConfig.getClass());
            assertEquals(config, parsedConfig);
            assertEquals(config, legacyConfig);
        }
    }

    @Test
    public void testFileConfigTypeHandler_rejectsUnregisteredTypeWithoutConstruction() {
        // 准备参数
        FileConfigDO.FileClientConfigTypeHandler handler = new FileConfigDO.FileClientConfigTypeHandler(FileClientConfig.class);
        EmptyFileClientConfig.constructed = 0;
        String json = "{\"@class\":\"" + EmptyFileClientConfig.class.getName() + "\",\"secret\":\"synthetic-secret\"}";

        // 调用，并断言异常
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> handler.parse(json));
        // 断言：未构造未注册的类型，异常信息不包含配置内容
        assertEquals(0, EmptyFileClientConfig.constructed);
        assertFalse(error.getMessage().contains("synthetic-secret"));
    }

    @Test
    public void testFileConfigTypeHandler_rejectsMissingUnknownAndNonConfigType() {
        // 准备参数
        FileConfigDO.FileClientConfigTypeHandler handler = new FileConfigDO.FileClientConfigTypeHandler(FileClientConfig.class);
        for (String json : new String[]{"{}", "{\"@class\":42}", "not-json", "{\"@class\":\"unknown.MissingConfig\"}", "{\"@class\":\"java.lang.String\"}"}) {
            // 调用，并断言异常
            assertThrows(IllegalArgumentException.class, () -> handler.parse(json));
        }
    }

    private FileConfigDO randomFileConfigDO() {
        return randomPojo(FileConfigDO.class).setStorage(randomEle(FileStorageEnum.values()).getStorage())
                .setConfig(new LocalFileClientConfig().setBasePath("/test").setDomain("https://example.invalid"));
    }

    @Data
    public static class EmptyFileClientConfig implements FileClientConfig, Serializable {

        private static int constructed;

        public EmptyFileClientConfig() {
            constructed++;
        }

    }

}
