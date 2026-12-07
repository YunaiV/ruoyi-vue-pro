package cn.iocoder.yudao.module.mp.service.material;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import cn.iocoder.yudao.module.mp.controller.admin.material.vo.MpMaterialPageReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.material.vo.MpMaterialUploadNewsImageReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.material.vo.MpMaterialUploadPermanentReqVO;
import cn.iocoder.yudao.module.mp.controller.admin.material.vo.MpMaterialUploadTemporaryReqVO;
import cn.iocoder.yudao.module.mp.dal.dataobject.account.MpAccountDO;
import cn.iocoder.yudao.module.mp.dal.dataobject.material.MpMaterialDO;
import cn.iocoder.yudao.module.mp.dal.mysql.material.MpMaterialMapper;
import cn.iocoder.yudao.module.mp.framework.mp.core.MpServiceFactory;
import cn.iocoder.yudao.module.mp.service.account.MpAccountService;
import jakarta.annotation.Resource;
import me.chanjar.weixin.common.bean.result.WxMediaUploadResult;
import me.chanjar.weixin.common.error.WxError;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpMaterialService;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.material.WxMediaImgUploadResult;
import me.chanjar.weixin.mp.bean.material.WxMpMaterial;
import me.chanjar.weixin.mp.bean.material.WxMpMaterialUploadResult;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MATERIAL_DELETE_FAIL;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.mp.enums.ErrorCodeConstants.MATERIAL_UPLOAD_FAIL;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MpMaterialServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MpMaterialServiceImpl.class)
public class MpMaterialServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MpMaterialServiceImpl materialService;

    @Resource
    private MpMaterialMapper mpMaterialMapper;

    @MockitoBean
    private MpAccountService mpAccountService;
    @MockitoBean
    private FileApi fileApi;
    @MockitoBean
    private MpServiceFactory mpServiceFactory;

    /**
     * 公众号平台的 SDK，由 {@link #mpServiceFactory} 返回
     */
    private WxMpService mpService;
    private WxMpMaterialService mpMaterialService;

    /**
     * 模拟系统临时目录中，与上传原始文件名相同的其它文件
     */
    private File victimFile;

    @BeforeEach
    public void setUp() {
        mpService = mock(WxMpService.class);
        mpMaterialService = mock(WxMpMaterialService.class);
        victimFile = FileUtil.writeUtf8String("victim", new File(FileUtil.getTmpDir(), IdUtil.fastSimpleUUID() + ".jpg"));
    }

    @AfterEach
    public void tearDown() {
        FileUtil.del(victimFile);
    }

    @Test
    public void testUploadTemporaryMaterial_originalFilenameNotUsed() throws Exception {
        // 准备参数：原始文件名与临时目录中的其它文件同名
        MpMaterialUploadTemporaryReqVO reqVO = new MpMaterialUploadTemporaryReqVO();
        reqVO.setAccountId(1L);
        reqVO.setType("image");
        reqVO.setFile(buildMultipartFile(victimFile.getName()));
        // mock 方法
        mockMpService();
        mockUploadFile();
        List<File> uploadFiles = new ArrayList<>();
        when(mpMaterialService.mediaUpload(eq("image"), any(File.class))).thenAnswer(invocation -> {
            File file = invocation.getArgument(1);
            assertTempFile(file, ".jpg");
            uploadFiles.add(file);
            return buildMediaUploadResult();
        });

        // 调用
        materialService.uploadTemporaryMaterial(reqVO);
        // 断言：同名文件未被覆盖、删除；临时文件已清理
        assertEquals(1, uploadFiles.size());
        assertTrue(victimFile.exists());
        assertEquals("victim", FileUtil.readUtf8String(victimFile));
        assertFalse(uploadFiles.get(0).exists());
    }

    @Test
    public void testUploadTemporaryMaterial_traversalFilename() throws Exception {
        // 准备参数：原始文件名包含目录穿越与绝对路径
        MpMaterialUploadTemporaryReqVO reqVO = new MpMaterialUploadTemporaryReqVO();
        reqVO.setAccountId(1L);
        reqVO.setType("image");
        reqVO.setFile(buildMultipartFile("../../" + victimFile.getAbsolutePath()));
        // mock 方法
        mockMpService();
        mockUploadFile();
        List<File> uploadFiles = new ArrayList<>();
        when(mpMaterialService.mediaUpload(eq("image"), any(File.class))).thenAnswer(invocation -> {
            File file = invocation.getArgument(1);
            assertTempFile(file, ".jpg");
            uploadFiles.add(file);
            return buildMediaUploadResult();
        });

        // 调用
        materialService.uploadTemporaryMaterial(reqVO);
        // 断言
        assertEquals("victim", FileUtil.readUtf8String(victimFile));
        assertFalse(uploadFiles.get(0).exists());
    }

    @Test
    public void testUploadTemporaryMaterial_sameFilenameConcurrent() throws Exception {
        // 准备参数：两次上传相同的原始文件名
        MpMaterialUploadTemporaryReqVO reqVO = new MpMaterialUploadTemporaryReqVO();
        reqVO.setAccountId(1L);
        reqVO.setType("image");
        reqVO.setFile(buildMultipartFile("same.jpg"));
        // mock 方法
        mockMpService();
        mockUploadFile();
        List<File> uploadFiles = new ArrayList<>();
        when(mpMaterialService.mediaUpload(eq("image"), any(File.class))).thenAnswer(invocation -> {
            File file = invocation.getArgument(1);
            assertTempFile(file, ".jpg");
            uploadFiles.add(file);
            return buildMediaUploadResult();
        });

        // 调用
        materialService.uploadTemporaryMaterial(reqVO);
        materialService.uploadTemporaryMaterial(reqVO);
        // 断言：每次都是独立的临时文件
        assertEquals(2, uploadFiles.size());
        assertNotEquals(uploadFiles.get(0).getAbsolutePath(), uploadFiles.get(1).getAbsolutePath());
    }

    @Test
    public void testUploadTemporaryMaterial_wxError() throws Exception {
        // 准备参数
        MpMaterialUploadTemporaryReqVO reqVO = new MpMaterialUploadTemporaryReqVO();
        reqVO.setAccountId(1L);
        reqVO.setType("image");
        reqVO.setFile(buildMultipartFile(victimFile.getName()));
        // mock 方法
        mockMpService();
        List<File> uploadFiles = new ArrayList<>();
        when(mpMaterialService.mediaUpload(eq("image"), any(File.class))).thenAnswer(invocation -> {
            uploadFiles.add(invocation.getArgument(1));
            throw new WxErrorException(WxError.builder().errorCode(40001).errorMsg("invalid").build());
        });

        // 调用，并断言异常
        assertServiceException(() -> materialService.uploadTemporaryMaterial(reqVO), MATERIAL_UPLOAD_FAIL, "invalid");
        // 断言：失败时，也只清理自己创建的临时文件
        assertFalse(uploadFiles.get(0).exists());
        assertEquals("victim", FileUtil.readUtf8String(victimFile));
    }

    @Test
    public void testUploadPermanentMaterial_originalFilenameNotUsed() throws Exception {
        // 准备参数
        MpMaterialUploadPermanentReqVO reqVO = new MpMaterialUploadPermanentReqVO();
        reqVO.setAccountId(1L);
        reqVO.setType("image");
        reqVO.setName("永久素材");
        reqVO.setFile(buildMultipartFile(victimFile.getName()));
        // mock 方法
        mockMpService();
        mockUploadFile();
        List<File> uploadFiles = new ArrayList<>();
        when(mpMaterialService.materialFileUpload(eq("image"), any(WxMpMaterial.class))).thenAnswer(invocation -> {
            WxMpMaterial material = invocation.getArgument(1);
            assertTempFile(material.getFile(), ".jpg");
            uploadFiles.add(material.getFile());
            WxMpMaterialUploadResult result = new WxMpMaterialUploadResult();
            result.setMediaId("media_02");
            return result;
        });

        // 调用
        materialService.uploadPermanentMaterial(reqVO);
        // 断言
        assertEquals("victim", FileUtil.readUtf8String(victimFile));
        assertFalse(uploadFiles.get(0).exists());
    }

    @Test
    public void testUploadNewsImage_originalFilenameNotUsed() throws Exception {
        // 准备参数：扩展名不合法时，不保留扩展名
        MpMaterialUploadNewsImageReqVO reqVO = new MpMaterialUploadNewsImageReqVO();
        reqVO.setAccountId(1L);
        reqVO.setFile(buildMultipartFile(victimFile.getName() + ".p%ng"));
        // mock 方法
        when(mpServiceFactory.getRequiredMpService(eq(1L))).thenReturn(mpService);
        when(mpService.getMaterialService()).thenReturn(mpMaterialService);
        List<File> uploadFiles = new ArrayList<>();
        when(mpMaterialService.mediaImgUpload(any(File.class))).thenAnswer(invocation -> {
            File file = invocation.getArgument(0);
            assertTempFile(file, ".tmp");
            uploadFiles.add(file);
            WxMediaImgUploadResult result = new WxMediaImgUploadResult();
            result.setUrl("https://mmbiz.qpic.cn/test.jpg");
            return result;
        });

        // 调用
        String url = materialService.uploadNewsImage(reqVO);
        // 断言
        assertEquals("https://mmbiz.qpic.cn/test.jpg", url);
        assertEquals("victim", FileUtil.readUtf8String(victimFile));
        assertFalse(uploadFiles.get(0).exists());
    }

    @Test
    public void testDownloadMaterialUrl_exists() {
        // mock 数据（素材已经保存过）
        insertMaterial(1L, "media_01", "image", false);

        // 调用
        String url = materialService.downloadMaterialUrl(1L, "media_01", "image");
        // 断言：直接返回已保存的地址，不再访问公众号平台，也不重复保存
        assertEquals("https://www.iocoder.cn/media_01", url);
        verify(mpServiceFactory, never()).getMpService(anyLong());
        assertEquals(1, mpMaterialMapper.selectCount());
    }

    @Test
    public void testDownloadMaterialUrl_download() throws Exception {
        // mock 方法（素材没有保存过，从公众号平台下载后转存到文件服务）
        when(mpServiceFactory.getMpService(eq(1L))).thenReturn(mpService);
        when(mpService.getMaterialService()).thenReturn(mpMaterialService);
        when(mpMaterialService.mediaDownload(eq("media_01"))).thenReturn(victimFile);
        mockUploadFile();

        // 调用
        String url = materialService.downloadMaterialUrl(1L, "media_01", "image");
        // 断言：返回文件服务的地址，并保存成临时素材
        assertEquals("https://www.iocoder.cn/media.jpg", url);
        MpMaterialDO material = mpMaterialMapper.selectByAccountIdAndMediaId(1L, "media_01");
        assertNotNull(material);
        assertEquals(1L, material.getAccountId());
        assertEquals("wx_app", material.getAppId());
        assertEquals("media_01", material.getMediaId());
        assertEquals("image", material.getType());
        assertEquals("https://www.iocoder.cn/media.jpg", material.getUrl());
        assertFalse(material.getPermanent());
    }

    @Test
    public void testDownloadMaterialUrl_downloadFail() throws Exception {
        // mock 方法（素材没有保存过，公众号平台一直下载失败）
        when(mpServiceFactory.getMpService(eq(1L))).thenReturn(mpService);
        when(mpService.getMaterialService()).thenReturn(mpMaterialService);
        when(mpMaterialService.mediaDownload(eq("media_01")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(40007).errorMsg("invalid media_id").build()));

        // 调用
        String url = materialService.downloadMaterialUrl(1L, "media_01", "image");
        // 断言：重试 3 次后返回空，不保存素材
        assertNull(url);
        verify(mpMaterialService, times(3)).mediaDownload(eq("media_01"));
        assertEquals(0, mpMaterialMapper.selectCount());
    }

    @Test
    public void testDeleteMaterial_permanent() throws Exception {
        // mock 数据（永久素材）
        MpMaterialDO material = insertMaterial(1L, "media_01", "image", true);
        // mock 方法
        when(mpServiceFactory.getRequiredMpService(eq("wx_app"))).thenReturn(mpService);
        when(mpService.getMaterialService()).thenReturn(mpMaterialService);

        // 调用
        materialService.deleteMaterial(material.getId());
        // 断言：先从公众号平台删除，再删除本地记录
        verify(mpMaterialService).materialDelete(eq("media_01"));
        assertNull(mpMaterialMapper.selectById(material.getId()));
    }

    @Test
    public void testDeleteMaterial_permanentWxError() throws Exception {
        // mock 数据（永久素材）
        MpMaterialDO material = insertMaterial(1L, "media_01", "image", true);
        // mock 方法（公众号平台删除失败）
        when(mpServiceFactory.getRequiredMpService(eq("wx_app"))).thenReturn(mpService);
        when(mpService.getMaterialService()).thenReturn(mpMaterialService);
        when(mpMaterialService.materialDelete(eq("media_01")))
                .thenThrow(new WxErrorException(WxError.builder().errorCode(40007).errorMsg("invalid media_id").build()));

        // 调用，并断言异常
        assertServiceException(() -> materialService.deleteMaterial(material.getId()), MATERIAL_DELETE_FAIL, "invalid media_id");
        // 断言：本地记录未被删除
        assertNotNull(mpMaterialMapper.selectById(material.getId()));
    }

    @Test
    public void testDeleteMaterial_temporary() {
        // mock 数据（临时素材）
        MpMaterialDO material = insertMaterial(1L, "media_01", "image", false);

        // 调用
        materialService.deleteMaterial(material.getId());
        // 断言：临时素材只删除本地记录，不访问公众号平台
        assertNull(mpMaterialMapper.selectById(material.getId()));
        verify(mpServiceFactory, never()).getRequiredMpService(anyString());
    }

    @Test
    public void testDeleteMaterial_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> materialService.deleteMaterial(10L), MATERIAL_NOT_EXISTS);
    }

    @Test
    public void testGetMaterialPage() {
        // mock 数据：命中的一条，以及账号、类型、是否永久各差一项的三条
        MpMaterialDO material = insertMaterial(1L, "media_01", "image", true);
        insertMaterial(2L, "media_02", "image", true);
        insertMaterial(1L, "media_03", "voice", true);
        insertMaterial(1L, "media_04", "image", false);
        // 准备参数
        MpMaterialPageReqVO reqVO = new MpMaterialPageReqVO();
        reqVO.setAccountId(1L);
        reqVO.setType("image");
        reqVO.setPermanent(true);

        // 调用
        PageResult<MpMaterialDO> pageResult = materialService.getMaterialPage(reqVO);
        // 断言：只返回当前账号、类型和是否永久都匹配的素材
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(material.getId(), pageResult.getList().get(0).getId());
        assertEquals("media_01", pageResult.getList().get(0).getMediaId());
    }

    @Test
    public void testGetMaterialPage_onlyAccount() {
        // mock 数据：当前账号的两条，其它账号的一条
        MpMaterialDO image = insertMaterial(1L, "media_01", "image", true);
        MpMaterialDO voice = insertMaterial(1L, "media_02", "voice", false);
        insertMaterial(2L, "media_03", "image", true);
        // 准备参数：不传类型和是否永久
        MpMaterialPageReqVO reqVO = new MpMaterialPageReqVO();
        reqVO.setAccountId(1L);

        // 调用
        PageResult<MpMaterialDO> pageResult = materialService.getMaterialPage(reqVO);
        // 断言：返回当前账号的全部素材，按编号倒序，不含其它账号的
        assertEquals(2, pageResult.getTotal());
        assertEquals(voice.getId(), pageResult.getList().get(0).getId());
        assertEquals(image.getId(), pageResult.getList().get(1).getId());
    }

    private MpMaterialDO insertMaterial(Long accountId, String mediaId, String type, Boolean permanent) {
        MpMaterialDO material = MpMaterialDO.builder().accountId(accountId).appId(accountId == 1L ? "wx_app" : "wx_other")
                .mediaId(mediaId).type(type).permanent(permanent).url("https://www.iocoder.cn/" + mediaId).build();
        mpMaterialMapper.insert(material);
        return material;
    }

    private void mockMpService() {
        when(mpServiceFactory.getRequiredMpService(eq(1L))).thenReturn(mpService);
        when(mpService.getMaterialService()).thenReturn(mpMaterialService);
    }

    private void mockUploadFile() {
        when(fileApi.createFile(any(byte[].class), anyString())).thenReturn("https://www.iocoder.cn/media.jpg");
        when(mpAccountService.getRequiredAccount(eq(1L))).thenReturn(new MpAccountDO().setId(1L).setAppId("wx_app"));
    }

    private static WxMediaUploadResult buildMediaUploadResult() {
        WxMediaUploadResult result = new WxMediaUploadResult();
        result.setMediaId("media_01");
        return result;
    }

    private static MockMultipartFile buildMultipartFile(String originalFilename) {
        return new MockMultipartFile("file", originalFilename, "image/jpeg",
                "content".getBytes(StandardCharsets.UTF_8));
    }

    private static void assertTempFile(File file, String suffix) throws Exception {
        assertTrue(file.exists());
        assertEquals(FileUtil.getTmpDir().getCanonicalFile(), file.getParentFile().getCanonicalFile());
        assertTrue(file.getName().startsWith("mp-material-"));
        assertTrue(file.getName().endsWith(suffix));
        assertEquals("content", FileUtil.readUtf8String(file));
    }

}
