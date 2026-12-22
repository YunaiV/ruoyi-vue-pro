package cn.iocoder.yudao.module.promotion.service.seckill;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.ArrayUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.promotion.controller.admin.seckill.vo.config.SeckillConfigPageReqVO;
import cn.iocoder.yudao.module.promotion.controller.admin.seckill.vo.config.SeckillConfigSaveReqVO;
import cn.iocoder.yudao.module.promotion.dal.dataobject.seckill.SeckillConfigDO;
import cn.iocoder.yudao.module.promotion.dal.mysql.seckill.seckillconfig.SeckillConfigMapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.jackson.JacksonAutoConfiguration;
import org.springframework.context.annotation.Import;

import jakarta.annotation.Resource;
import java.util.List;
import java.util.function.Consumer;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.findFirst;
import static cn.iocoder.yudao.framework.common.util.object.ObjectUtils.cloneIgnoreId;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertPojoEquals;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.promotion.enums.ErrorCodeConstants.SECKILL_CONFIG_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * {@link SeckillConfigServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import({SeckillConfigServiceImpl.class, JacksonAutoConfiguration.class})
// TODO 芋艿：后续要 review 下
public class SeckillConfigServiceImplTest extends BaseDbUnitTest {

    @Resource
    private SeckillConfigServiceImpl seckillConfigService;

    @Resource
    private SeckillConfigMapper seckillConfigMapper;

    @Resource
    private ObjectMapper objectMapper;

    @Test
    public void testJacksonSerialize() throws JsonProcessingException {
        // 准备参数
        SeckillConfigSaveReqVO reqVO = randomPojo(SeckillConfigSaveReqVO.class, o -> {
            o.setStartTime("09:00:00");
            o.setEndTime("10:00:00");
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        });

        // 调用
        String json = objectMapper.writeValueAsString(reqVO);
        // 断言：字段正常输出
        JsonNode node = objectMapper.readTree(json);
        assertEquals(reqVO.getName(), node.get("name").asText());
        assertEquals("09:00:00", node.get("startTime").asText());
        assertEquals("10:00:00", node.get("endTime").asText());
        assertEquals(reqVO.getSliderPicUrls().size(), node.get("sliderPicUrls").size());
        assertEquals(reqVO.getStatus(), node.get("status").asInt());
        // 断言：时间点的校验方法不参与序列化
        assertFalse(node.has("validStartTimeValid"));
        assertFalse(node.has("validEndTimeValid"));
    }

    @Test
    public void testCreateSeckillConfig_success() {
        // 准备参数
        SeckillConfigSaveReqVO reqVO = randomPojo(SeckillConfigSaveReqVO.class, o -> {
            o.setStartTime("09:00:00");
            o.setEndTime("10:00:00");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });

        // 调用
        Long seckillConfigId = seckillConfigService.createSeckillConfig(reqVO);
        // 断言
        assertNotNull(seckillConfigId);
        // 校验记录的属性是否正确
        SeckillConfigDO seckillConfig = seckillConfigMapper.selectById(seckillConfigId);
        assertPojoEquals(reqVO, seckillConfig, "id");
    }

    @Test
    public void testUpdateSeckillConfig_success() {
        // mock 数据（原时段 09:00:00 至 10:00:00，状态开启）
        SeckillConfigDO dbSeckillConfig = randomSeckillConfigDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        seckillConfigMapper.insert(dbSeckillConfig);// @Sql: 先插入出一条存在的数据
        // 准备参数
        SeckillConfigSaveReqVO reqVO = randomPojo(SeckillConfigSaveReqVO.class, o -> {
            o.setId(dbSeckillConfig.getId()); // 设置更新的 ID
            o.setStartTime("09:30:00"); // 与自身原时段重叠，更新时应排除自己
            o.setEndTime("10:30:00");
            o.setStatus(CommonStatusEnum.DISABLE.getStatus()); // 与原状态不同，覆盖状态的修改
        });

        // 调用
        seckillConfigService.updateSeckillConfig(reqVO);
        // 断言：校验是否更新正确
        SeckillConfigDO seckillConfig = seckillConfigMapper.selectById(reqVO.getId()); // 获取最新的
        assertPojoEquals(reqVO, seckillConfig);
    }

    @Test
    public void testUpdateSeckillConfig_notExists() {
        // 准备参数
        SeckillConfigSaveReqVO reqVO = randomPojo(SeckillConfigSaveReqVO.class);

        // 调用，并断言异常
        assertServiceException(() -> seckillConfigService.updateSeckillConfig(reqVO), SECKILL_CONFIG_NOT_EXISTS);
    }

    @Test
    public void testDeleteSeckillConfig_success() {
        // mock 数据
        SeckillConfigDO dbSeckillConfig = randomPojo(SeckillConfigDO.class);
        seckillConfigMapper.insert(dbSeckillConfig);// @Sql: 先插入出一条存在的数据
        // 准备参数
        Long id = dbSeckillConfig.getId();

        // 调用
        seckillConfigService.deleteSeckillConfig(id);
        // 断言：校验数据不存在了
        assertNull(seckillConfigMapper.selectById(id));
    }

    @Test
    public void testDeleteSeckillConfig_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> seckillConfigService.deleteSeckillConfig(id), SECKILL_CONFIG_NOT_EXISTS);
    }

    @Test
    public void testGetSeckillConfigPage() {
        // mock 数据
        SeckillConfigDO dbSeckillConfig = randomSeckillConfigDO(o -> { // 等会查询到
            o.setName("早上场");
            o.setStatus(CommonStatusEnum.ENABLE.getStatus());
        });
        seckillConfigMapper.insert(dbSeckillConfig);
        // 测试 name 不匹配
        seckillConfigMapper.insert(cloneIgnoreId(dbSeckillConfig, o -> o.setName("晚上场")));
        // 测试 status 不匹配
        seckillConfigMapper.insert(cloneIgnoreId(dbSeckillConfig, o -> o.setStatus(CommonStatusEnum.DISABLE.getStatus())));
        // 准备参数
        SeckillConfigPageReqVO reqVO = new SeckillConfigPageReqVO();
        reqVO.setName("早上");
        reqVO.setStatus(CommonStatusEnum.ENABLE.getStatus());

        // 调用
        PageResult<SeckillConfigDO> pageResult = seckillConfigService.getSeckillConfigPage(reqVO);
        // 断言
        assertEquals(1, pageResult.getTotal());
        assertEquals(1, pageResult.getList().size());
        assertPojoEquals(dbSeckillConfig, pageResult.getList().get(0));
    }

    @Test
    public void testGetSeckillConfigList() {
        // mock 数据
        SeckillConfigDO dbSeckillConfig01 = randomSeckillConfigDO(o -> o.setStatus(CommonStatusEnum.ENABLE.getStatus()));
        seckillConfigMapper.insert(dbSeckillConfig01);
        SeckillConfigDO dbSeckillConfig02 = randomSeckillConfigDO(o -> {
            o.setStartTime("11:00:00");
            o.setEndTime("12:00:00");
            o.setStatus(CommonStatusEnum.DISABLE.getStatus());
        });
        seckillConfigMapper.insert(dbSeckillConfig02);

        // 调用
        List<SeckillConfigDO> list = seckillConfigService.getSeckillConfigList();
        // 断言：开启、关闭的时段都返回
        assertEquals(2, list.size());
        assertPojoEquals(dbSeckillConfig01, findFirst(list, config -> config.getId().equals(dbSeckillConfig01.getId())));
        assertPojoEquals(dbSeckillConfig02, findFirst(list, config -> config.getId().equals(dbSeckillConfig02.getId())));
    }

    /**
     * 构建秒杀时段：编号置空，插入时生成；时段为 09:00:00 至 10:00:00
     *
     * @param consumers 额外的字段设置
     * @return 秒杀时段
     */
    @SafeVarargs
    private static SeckillConfigDO randomSeckillConfigDO(Consumer<SeckillConfigDO>... consumers) {
        Consumer<SeckillConfigDO> consumer = o -> {
            o.setId(null);
            o.setStartTime("09:00:00");
            o.setEndTime("10:00:00");
        };
        return randomPojo(SeckillConfigDO.class, ArrayUtils.append(consumer, consumers));
    }

}
