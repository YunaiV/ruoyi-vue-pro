package cn.iocoder.yudao.module.ai1.service.creation.image;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.image.vo.AiImagePublicPageReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai1.dal.mysql.creation.image.AiImageMapper;
import cn.iocoder.yudao.module.ai1.enums.creation.image.AiImageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.service.model.AiModelProviderService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.Arrays;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link AiImageServiceImpl} 的单元测试类：使用真实的 Mapper，覆盖「我的」与公开市场的数据范围
 *
 * 绘图、Midjourney、超时等流程见 {@link AiImageServiceImplUnitTest}，这里不重复
 *
 * @author 芋道源码
 */
@Import(AiImageServiceImpl.class)
public class AiImageServiceImplTest extends BaseDbUnitTest {

    private static final Long USER_ID = 1L;
    private static final Long OTHER_USER_ID = 2L;

    @Resource
    private AiImageServiceImpl imageService;

    @Resource
    private AiImageMapper imageMapper;

    @MockitoBean
    private AiModelService modelService;
    @MockitoBean
    private AiModelProviderService modelProviderService;
    @MockitoBean
    private FileApi fileApi;

    @Test
    public void testGetImageMyPage() {
        // mock 数据
        AiImageDO image1 = insertImage(USER_ID, AiImageStatusEnum.SUCCESS.getStatus(), false);
        AiImageDO image2 = insertImage(USER_ID, AiImageStatusEnum.IN_PROGRESS.getStatus(), false);
        // 测试 userId 不匹配：他人公开的绘图也不出现在「我的」分页
        insertImage(OTHER_USER_ID, AiImageStatusEnum.SUCCESS.getStatus(), true);

        // 调用
        PageResult<AiImageDO> pageResult = imageService.getImageMyPage(USER_ID, new PageParam());
        // 断言：只有本人的绘图，按编号倒序
        assertEquals(2, pageResult.getTotal());
        assertEquals(Arrays.asList(image2.getId(), image1.getId()), convertList(pageResult.getList(), AiImageDO::getId));
    }

    @Test
    public void testGetImagePublicPage() {
        // mock 数据
        AiImageDO dbImage = insertImage(OTHER_USER_ID, AiImageStatusEnum.SUCCESS.getStatus(), true);
        // 测试 publicStatus 不匹配
        insertImage(OTHER_USER_ID, AiImageStatusEnum.SUCCESS.getStatus(), false);
        // 测试 status 不匹配：公开但失败、公开但进行中
        insertImage(OTHER_USER_ID, AiImageStatusEnum.FAIL.getStatus(), true);
        insertImage(USER_ID, AiImageStatusEnum.IN_PROGRESS.getStatus(), true);

        // 调用
        PageResult<AiImageDO> pageResult = imageService.getImagePublicPage(new AiImagePublicPageReqVO());
        // 断言：只有公开且已完成的绘图
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertEquals(dbImage.getId(), pageResult.getList().get(0).getId());
    }

    @Test
    public void testGetImagePublic_success() {
        // mock 数据
        AiImageDO dbImage = insertImage(OTHER_USER_ID, AiImageStatusEnum.SUCCESS.getStatus(), true);

        // 调用
        AiImageDO image = imageService.getImagePublic(dbImage.getId());
        // 断言
        assertEquals(dbImage.getId(), image.getId());
        assertEquals(OTHER_USER_ID, image.getUserId());
    }

    @Test
    public void testDeleteImageMy_success() {
        // mock 数据
        AiImageDO dbImage = insertImage(USER_ID, AiImageStatusEnum.SUCCESS.getStatus(), false);
        AiImageDO otherImage = insertImage(OTHER_USER_ID, AiImageStatusEnum.SUCCESS.getStatus(), false);

        // 调用
        imageService.deleteImageMy(dbImage.getId(), USER_ID);
        // 断言：只删除本人的这一条
        assertNull(imageMapper.selectById(dbImage.getId()));
        assertNotNull(imageMapper.selectById(otherImage.getId()));
    }

    private AiImageDO insertImage(Long userId, Integer status, Boolean publicStatus) {
        AiImageDO image = new AiImageDO().setUserId(userId).setPrompt("一只猫").setPlatform(AiPlatformEnum.OPENAI.getPlatform())
                .setModel("dall-e-3").setWidth(1024).setHeight(1024).setStatus(status).setPublicStatus(publicStatus);
        imageMapper.insert(image);
        return image;
    }

}
