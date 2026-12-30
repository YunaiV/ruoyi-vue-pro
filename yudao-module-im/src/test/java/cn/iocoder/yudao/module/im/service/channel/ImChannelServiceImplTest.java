package cn.iocoder.yudao.module.im.service.channel;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.im.controller.admin.manager.channel.vo.channel.ImChannelSaveReqVO;
import cn.iocoder.yudao.module.im.dal.dataobject.channel.ImChannelDO;
import cn.iocoder.yudao.module.im.dal.dataobject.channel.ImChannelMaterialDO;
import cn.iocoder.yudao.module.im.dal.mysql.channel.ImChannelMapper;
import cn.iocoder.yudao.module.im.dal.mysql.channel.ImChannelMaterialMapper;
import cn.iocoder.yudao.module.im.enums.channel.ImChannelMaterialTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;

import java.util.Arrays;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_CODE_DUPLICATED;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_HAS_MATERIAL;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_IS_DISABLE;
import static cn.iocoder.yudao.module.im.enums.ErrorCodeConstants.IM_CHANNEL_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ImChannelServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({ImChannelServiceImpl.class, ImChannelMaterialServiceImpl.class})
public class ImChannelServiceImplTest extends BaseDbUnitTest {

    private static final Integer ENABLE = CommonStatusEnum.ENABLE.getStatus();
    private static final Integer DISABLE = CommonStatusEnum.DISABLE.getStatus();

    @Resource
    private ImChannelServiceImpl channelService;

    @Resource
    private ImChannelMapper channelMapper;
    @Resource
    private ImChannelMaterialMapper channelMaterialMapper;

    @Test
    public void testCreateChannel_success() {
        // 准备参数
        ImChannelSaveReqVO reqVO = buildSaveReqVO(null, "notice", "系统通知");

        // 调用
        Long id = channelService.createChannel(reqVO);
        // 断言
        ImChannelDO channel = channelMapper.selectById(id);
        assertEquals("notice", channel.getCode());
        assertEquals("系统通知", channel.getName());
        assertEquals(ENABLE, channel.getStatus());
    }

    @Test
    public void testCreateChannel_codeDuplicated() {
        // mock 数据
        insertChannel("notice", 1, ENABLE);
        // 准备参数
        ImChannelSaveReqVO reqVO = buildSaveReqVO(null, "notice", "另一个频道");

        // 调用，并断言异常
        assertServiceException(() -> channelService.createChannel(reqVO), IM_CHANNEL_CODE_DUPLICATED, "notice");
        // 断言：没有新增频道
        assertEquals(1, channelMapper.selectCount());
    }

    @Test
    public void testUpdateChannel_success() {
        // mock 数据
        ImChannelDO channel = insertChannel("notice", 1, ENABLE);
        // 准备参数：编码不变，只改名称
        ImChannelSaveReqVO reqVO = buildSaveReqVO(channel.getId(), "notice", "新名称");

        // 调用
        channelService.updateChannel(reqVO);
        // 断言：编码和自己相同不算重复
        assertEquals("新名称", channelMapper.selectById(channel.getId()).getName());
    }

    @Test
    public void testUpdateChannel_codeDuplicated() {
        // mock 数据
        ImChannelDO channel = insertChannel("notice", 1, ENABLE);
        insertChannel("activity", 2, ENABLE);
        // 准备参数：改成另一个频道的编码
        ImChannelSaveReqVO reqVO = buildSaveReqVO(channel.getId(), "activity", "系统通知");

        // 调用，并断言异常
        assertServiceException(() -> channelService.updateChannel(reqVO), IM_CHANNEL_CODE_DUPLICATED, "activity");
        // 断言：编码没有被改
        assertEquals("notice", channelMapper.selectById(channel.getId()).getCode());
    }

    @Test
    public void testUpdateChannel_notExists() {
        // 准备参数
        ImChannelSaveReqVO reqVO = buildSaveReqVO(1024L, "notice", "系统通知");

        // 调用，并断言异常
        assertServiceException(() -> channelService.updateChannel(reqVO), IM_CHANNEL_NOT_EXISTS);
    }

    @Test
    public void testDeleteChannel_success() {
        // mock 数据：要删除的频道下没有素材，另一个频道下有素材
        ImChannelDO channel = insertChannel("notice", 1, ENABLE);
        ImChannelDO otherChannel = insertChannel("activity", 2, ENABLE);
        insertMaterial(otherChannel.getId());

        // 调用
        channelService.deleteChannel(channel.getId());
        // 断言：别的频道的素材不影响删除
        assertNull(channelMapper.selectById(channel.getId()));
        assertNotNull(channelMapper.selectById(otherChannel.getId()));
    }

    @Test
    public void testDeleteChannel_hasMaterial() {
        // mock 数据
        ImChannelDO channel = insertChannel("notice", 1, ENABLE);
        insertMaterial(channel.getId());

        // 调用，并断言异常
        assertServiceException(() -> channelService.deleteChannel(channel.getId()), IM_CHANNEL_HAS_MATERIAL);
        // 断言：频道未被删除
        assertNotNull(channelMapper.selectById(channel.getId()));
    }

    @Test
    public void testGetChannelListByStatus() {
        // mock 数据：两个启用的频道，排序值大的先插入；一个停用的频道
        ImChannelDO channel2 = insertChannel("activity", 2, ENABLE);
        ImChannelDO channel1 = insertChannel("notice", 1, ENABLE);
        insertChannel("closed", 0, DISABLE);

        // 调用
        List<ImChannelDO> channels = channelService.getChannelListByStatus(ENABLE);
        // 断言：只返回启用的频道，按排序值升序
        assertEquals(Arrays.asList(channel1.getId(), channel2.getId()), convertList(channels, ImChannelDO::getId));
    }

    @Test
    public void testValidateChannelExistsAndEnable_success() {
        // mock 数据
        ImChannelDO channel = insertChannel("notice", 1, ENABLE);

        // 调用，并断言
        assertDoesNotThrow(() -> channelService.validateChannelExistsAndEnable(channel.getId()));
    }

    @Test
    public void testValidateChannelExistsAndEnable_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> channelService.validateChannelExistsAndEnable(1024L), IM_CHANNEL_NOT_EXISTS);
    }

    @Test
    public void testValidateChannelExistsAndEnable_disabled() {
        // mock 数据
        ImChannelDO channel = insertChannel("notice", 1, DISABLE);

        // 调用，并断言异常
        assertServiceException(() -> channelService.validateChannelExistsAndEnable(channel.getId()), IM_CHANNEL_IS_DISABLE);
    }

    private static ImChannelSaveReqVO buildSaveReqVO(Long id, String code, String name) {
        ImChannelSaveReqVO reqVO = new ImChannelSaveReqVO();
        reqVO.setId(id);
        reqVO.setCode(code);
        reqVO.setName(name);
        reqVO.setSort(1);
        reqVO.setStatus(ENABLE);
        return reqVO;
    }

    private ImChannelDO insertChannel(String code, Integer sort, Integer status) {
        ImChannelDO channel = new ImChannelDO().setCode(code).setName(code).setSort(sort).setStatus(status);
        channelMapper.insert(channel);
        return channel;
    }

    private void insertMaterial(Long channelId) {
        channelMaterialMapper.insert(new ImChannelMaterialDO().setChannelId(channelId)
                .setType(ImChannelMaterialTypeEnum.CONTENT.getType()).setTitle("素材"));
    }

}
