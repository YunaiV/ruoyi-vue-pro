package cn.iocoder.yudao.module.im.service.channel;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.im.controller.admin.manager.channel.vo.material.ImChannelMaterialSaveReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.channel.ImChannelDO;
import cn.iocoder.yudao.module.im.dal.dataobject.channel.ImChannelMaterialDO;
import cn.iocoder.yudao.module.im.dal.dataobject.message.ImChannelMessageDO;
import cn.iocoder.yudao.module.im.dal.mysql.channel.ImChannelMapper;
import cn.iocoder.yudao.module.im.dal.mysql.channel.ImChannelMaterialMapper;
import cn.iocoder.yudao.module.im.dal.mysql.message.ImChannelMessageMapper;
import cn.iocoder.yudao.module.im.enums.ImContentTypeEnum;
import cn.iocoder.yudao.module.im.enums.channel.ImChannelMaterialTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.time.LocalDateTime;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_IS_DISABLE;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_MATERIAL_NOT_EXISTS;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_MATERIAL_USED;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ImChannelMaterialServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({ImChannelMaterialServiceImpl.class, ImChannelServiceImpl.class})
public class ImChannelMaterialServiceImplTest extends BaseDbUnitTest {

    @Resource
    private ImChannelMaterialServiceImpl channelMaterialService;

    @Resource
    private ImChannelMapper channelMapper;
    @Resource
    private ImChannelMaterialMapper channelMaterialMapper;
    @Resource
    private ImChannelMessageMapper channelMessageMapper;

    @Test
    public void testCreateMaterial_success() {
        // mock 数据
        ImChannelDO channel = insertChannel("notice");
        // 准备参数
        ImChannelMaterialSaveReqVO reqVO = buildSaveReqVO(null, channel.getId(), "版本更新");

        // 调用
        Long id = channelMaterialService.createMaterial(reqVO);
        // 断言
        ImChannelMaterialDO material = channelMaterialMapper.selectById(id);
        assertEquals(channel.getId(), material.getChannelId());
        assertEquals("版本更新", material.getTitle());
        assertEquals(ImChannelMaterialTypeEnum.CONTENT.getType(), material.getType());
    }

    @Test
    public void testCreateMaterial_channelNotExists() {
        // 准备参数：频道不存在
        ImChannelMaterialSaveReqVO reqVO = buildSaveReqVO(null, 1024L, "版本更新");

        // 调用，并断言异常
        assertServiceException(() -> channelMaterialService.createMaterial(reqVO), IM_CHANNEL_NOT_EXISTS);
        // 断言：没有新增素材
        assertEquals(0, channelMaterialMapper.selectCount());
    }

    @Test
    public void testCreateMaterial_channelDisabled() {
        // mock 数据：频道已停用
        ImChannelDO channel = insertChannel("notice", CommonStatusEnum.DISABLE.getStatus());
        // 准备参数
        ImChannelMaterialSaveReqVO reqVO = buildSaveReqVO(null, channel.getId(), "版本更新");

        // 调用，并断言异常
        assertServiceException(() -> channelMaterialService.createMaterial(reqVO), IM_CHANNEL_IS_DISABLE);
        // 断言：没有新增素材
        assertEquals(0, channelMaterialMapper.selectCount());
    }

    @Test
    public void testUpdateMaterial_notExists() {
        // mock 数据
        ImChannelDO channel = insertChannel("notice");
        // 准备参数：素材不存在
        ImChannelMaterialSaveReqVO reqVO = buildSaveReqVO(1024L, channel.getId(), "版本更新");

        // 调用，并断言异常
        assertServiceException(() -> channelMaterialService.updateMaterial(reqVO), IM_CHANNEL_MATERIAL_NOT_EXISTS);
    }

    @Test
    public void testUpdateMaterial_channelDisabled() {
        // mock 数据：素材所属频道已停用
        ImChannelDO channel = insertChannel("notice", CommonStatusEnum.DISABLE.getStatus());
        ImChannelMaterialDO material = insertMaterial(channel.getId());
        // 准备参数：频道未改变
        ImChannelMaterialSaveReqVO reqVO = buildSaveReqVO(material.getId(), channel.getId(), "版本更新");

        // 调用，并断言异常
        assertServiceException(() -> channelMaterialService.updateMaterial(reqVO), IM_CHANNEL_IS_DISABLE);
        // 断言：素材未被更新
        assertEquals("素材", channelMaterialMapper.selectById(material.getId()).getTitle());
    }

    @Test
    public void testDeleteMaterial_success() {
        // mock 数据：要删除的素材没有被推送过，同频道另一个素材被推送过
        ImChannelDO channel = insertChannel("notice");
        ImChannelMaterialDO material = insertMaterial(channel.getId());
        ImChannelMaterialDO usedMaterial = insertMaterial(channel.getId());
        insertMessage(channel.getId(), usedMaterial.getId());

        // 调用
        channelMaterialService.deleteMaterial(material.getId());
        // 断言：别的素材的推送记录不影响删除
        assertNull(channelMaterialMapper.selectById(material.getId()));
        assertNotNull(channelMaterialMapper.selectById(usedMaterial.getId()));
    }

    @Test
    public void testDeleteMaterial_used() {
        // mock 数据：素材已经被推送过
        ImChannelDO channel = insertChannel("notice");
        ImChannelMaterialDO material = insertMaterial(channel.getId());
        insertMessage(channel.getId(), material.getId());

        // 调用，并断言异常
        assertServiceException(() -> channelMaterialService.deleteMaterial(material.getId()), IM_CHANNEL_MATERIAL_USED);
        // 断言：素材未被删除
        assertNotNull(channelMaterialMapper.selectById(material.getId()));
    }

    @Test
    public void testGetMaterialCountByChannelId() {
        // mock 数据：频道 notice 下两个素材，频道 activity 下一个素材
        ImChannelDO channel = insertChannel("notice");
        ImChannelDO otherChannel = insertChannel("activity");
        insertMaterial(channel.getId());
        insertMaterial(channel.getId());
        insertMaterial(otherChannel.getId());

        // 调用
        Long count = channelMaterialService.getMaterialCountByChannelId(channel.getId());
        // 断言
        assertEquals(2L, count);
    }

    private static ImChannelMaterialSaveReqVO buildSaveReqVO(Long id, Long channelId, String title) {
        ImChannelMaterialSaveReqVO reqVO = new ImChannelMaterialSaveReqVO();
        reqVO.setId(id);
        reqVO.setChannelId(channelId);
        reqVO.setType(ImChannelMaterialTypeEnum.CONTENT.getType());
        reqVO.setTitle(title);
        return reqVO;
    }

    private ImChannelDO insertChannel(String code) {
        return insertChannel(code, CommonStatusEnum.ENABLE.getStatus());
    }

    private ImChannelDO insertChannel(String code, Integer status) {
        ImChannelDO channel = new ImChannelDO().setCode(code).setName(code).setSort(1)
                .setStatus(status);
        channelMapper.insert(channel);
        return channel;
    }

    private ImChannelMaterialDO insertMaterial(Long channelId) {
        ImChannelMaterialDO material = new ImChannelMaterialDO().setChannelId(channelId)
                .setType(ImChannelMaterialTypeEnum.CONTENT.getType()).setTitle("素材");
        channelMaterialMapper.insert(material);
        return material;
    }

    private void insertMessage(Long channelId, Long materialId) {
        channelMessageMapper.insert(new ImChannelMessageDO().setChannelId(channelId).setMaterialId(materialId)
                .setType(ImContentTypeEnum.MATERIAL.getType()).setSendTime(LocalDateTime.now()));
    }

}
