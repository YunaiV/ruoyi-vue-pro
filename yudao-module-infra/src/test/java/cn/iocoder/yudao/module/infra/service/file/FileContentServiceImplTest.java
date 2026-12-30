package cn.iocoder.yudao.module.infra.service.file;

import cn.hutool.core.io.IoUtil;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.dal.dataobject.file.FileContentDO;
import cn.iocoder.yudao.module.infra.dal.mysql.file.FileContentMapper;
import cn.iocoder.yudao.module.infra.framework.file.core.client.db.DBFileClient;
import cn.iocoder.yudao.module.infra.framework.file.core.client.db.DBFileClientConfig;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.io.ByteArrayInputStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link FileContentServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(FileContentServiceImpl.class)
public class FileContentServiceImplTest extends BaseDbUnitTest {

    private static final Long CONFIG_ID = 1L;
    private static final Long OTHER_CONFIG_ID = 2L;
    private static final String PATH = "20261223/yunai.txt";
    private static final String OTHER_PATH = "20261223/tudou.txt";

    @Resource
    private FileContentServiceImpl fileContentService;

    @Resource
    private FileContentMapper fileContentMapper;

    @Test
    public void testCreateFileContent() {
        // 准备参数
        byte[] content = new byte[]{1, 2, 3};

        // 调用
        Long id = fileContentService.createFileContent(CONFIG_ID, PATH, content);
        // 断言
        FileContentDO fileContent = fileContentMapper.selectById(id);
        assertEquals(CONFIG_ID, fileContent.getConfigId());
        assertEquals(PATH, fileContent.getPath());
        assertArrayEquals(content, fileContent.getContent());
    }

    @Test
    public void testDeleteFileContentListByConfigIdAndPath() {
        // mock 数据（同一配置、路径有两条）
        insertFileContent(CONFIG_ID, PATH, 1);
        insertFileContent(CONFIG_ID, PATH, 2);
        // mock 数据（configId 不匹配）
        FileContentDO otherConfigContent = insertFileContent(OTHER_CONFIG_ID, PATH, 3);
        // mock 数据（path 不匹配）
        FileContentDO otherPathContent = insertFileContent(CONFIG_ID, OTHER_PATH, 4);

        // 调用
        fileContentService.deleteFileContentListByConfigIdAndPath(CONFIG_ID, PATH);
        // 断言：匹配的全部删除，其它配置、路径的不受影响
        assertEquals(2, fileContentMapper.selectCount());
        assertNotNull(fileContentMapper.selectById(otherConfigContent.getId()));
        assertNotNull(fileContentMapper.selectById(otherPathContent.getId()));
    }

    @Test
    public void testGetLatestFileContentByConfigIdAndPath() {
        // mock 数据（同一配置、路径有两条）
        insertFileContent(CONFIG_ID, PATH, 1);
        FileContentDO latestContent = insertFileContent(CONFIG_ID, PATH, 2);
        // mock 数据（configId 不匹配）
        insertFileContent(OTHER_CONFIG_ID, PATH, 3);
        // mock 数据（path 不匹配）
        insertFileContent(CONFIG_ID, OTHER_PATH, 4);

        // 调用
        FileContentDO fileContent = fileContentService.getLatestFileContentByConfigIdAndPath(CONFIG_ID, PATH);
        // 断言：返回编号最大的一条
        assertEquals(latestContent.getId(), fileContent.getId());
        assertArrayEquals(new byte[]{2}, fileContent.getContent());
    }

    @Test
    public void testGetLatestFileContentByConfigIdAndPath_notExists() {
        // mock 数据（configId 不匹配）
        insertFileContent(OTHER_CONFIG_ID, PATH, 1);

        // 调用
        FileContentDO fileContent = fileContentService.getLatestFileContentByConfigIdAndPath(CONFIG_ID, PATH);
        // 断言
        assertNull(fileContent);
    }

    @Test
    public void testDBFileClient() {
        // 准备参数
        DBFileClient client = buildDBFileClient(CONFIG_ID);
        DBFileClient otherClient = buildDBFileClient(OTHER_CONFIG_ID);

        // 调用：先后按字节数组、文件流上传到同一路径
        String url = client.upload(new byte[]{1}, PATH, "text/plain");
        String streamUrl = client.upload(new ByteArrayInputStream(new byte[]{2, 3}), 2, PATH, "text/plain");
        // 断言：访问地址
        assertEquals("https://www.iocoder.cn/admin-api/infra/file/1/get/" + PATH, url);
        assertEquals(url, streamUrl);
        // 断言：读取到最后上传的内容，其它配置读取不到
        assertArrayEquals(new byte[]{2, 3}, client.getContent(PATH));
        assertArrayEquals(new byte[]{2, 3}, IoUtil.readBytes(client.getStream(PATH)));
        assertNull(otherClient.getContent(PATH));
        assertNull(otherClient.getStream(PATH));

        // 调用：其它配置删除同一路径
        otherClient.delete(PATH);
        // 断言：不影响当前配置
        assertArrayEquals(new byte[]{2, 3}, client.getContent(PATH));

        // 调用：当前配置删除
        client.delete(PATH);
        // 断言
        assertNull(client.getContent(PATH));
        assertNull(client.getStream(PATH));
    }

    private FileContentDO insertFileContent(Long configId, String path, int content) {
        FileContentDO fileContent = new FileContentDO().setConfigId(configId).setPath(path)
                .setContent(new byte[]{(byte) content});
        fileContentMapper.insert(fileContent);
        return fileContent;
    }

    private DBFileClient buildDBFileClient(Long configId) {
        DBFileClientConfig config = new DBFileClientConfig();
        config.setDomain("https://www.iocoder.cn");
        DBFileClient client = new DBFileClient(configId, config);
        client.init();
        return client;
    }

}
