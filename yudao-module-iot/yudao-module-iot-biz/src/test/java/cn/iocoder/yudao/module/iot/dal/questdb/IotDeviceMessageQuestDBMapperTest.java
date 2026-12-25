package cn.iocoder.yudao.module.iot.dal.questdb;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.message.IotDeviceMessagePageReqVO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceMessageDO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link IotDeviceMessageQuestDBMapper} 的单元测试
 *
 * Service 的用例 Mock 了存储 DAO，验证不了查询顺序，所以在这里用 H2 执行 Mapper XML 中的列表查询。
 * 建表、写入、count()、LIMIT lo, hi 是 QuestDB 方言，不在覆盖范围内
 *
 * @author 芋道源码
 */
public class IotDeviceMessageQuestDBMapperTest extends BaseDbUnitTest {

    private static final Long DEVICE_ID = 1L;

    @Resource
    private IotDeviceMessageQuestDBMapper deviceMessageMapper;

    @Resource
    private DataSource dataSource;

    @Test
    public void testSelectList_sameTs() {
        // mock 数据：同一毫秒写入上报、回复，上报的 id 更大
        insertMessage("z-post", 1000L, 800L, "r1", false);
        insertMessage("a-reply", 1000L, 900L, "r1", true);
        // mock 数据：ts、reportTime 都相同
        insertMessage("b-same", 1000L, 700L, "r2", false);
        insertMessage("c-same", 1000L, 700L, "r3", false);
        // mock 数据：ts 更晚，但是 reportTime 更早
        insertMessage("a-latest", 2000L, 100L, "r4", false);
        // 准备参数
        IotDeviceMessagePageReqVO reqVO = new IotDeviceMessagePageReqVO();
        reqVO.setDeviceId(DEVICE_ID);

        // 调用：不分页，H2 的 LIMIT 第二个参数是行数，与 QuestDB 的结束行不同
        List<IotDeviceMessageDO> list = deviceMessageMapper.selectList(reqVO, null, null);
        // 断言：先按 ts，再按 reportTime，最后按 id 倒序
        assertEquals(Arrays.asList("a-latest", "a-reply", "z-post", "c-same", "b-same"),
                convertList(list, IotDeviceMessageDO::getId));
    }

    @Test
    public void testSelectListByRequestIdsAndReply_sameTs() {
        // mock 数据：同一请求在同一毫秒写入两条回复，较早回复的 id 更大
        insertMessage("z-early", 1000L, 800L, "r1", true);
        insertMessage("a-late", 1000L, 900L, "r1", true);
        // mock 数据：请求消息、其它请求的回复，不匹配
        insertMessage("post", 1000L, 700L, "r1", false);
        insertMessage("other", 1000L, 950L, "r2", true);

        // 调用
        List<IotDeviceMessageDO> list = deviceMessageMapper.selectListByRequestIdsAndReply(
                DEVICE_ID, Collections.singletonList("r1"), true);
        // 断言：较晚的回复在前，消息对分页取每个请求的第一条回复
        assertEquals(Arrays.asList("a-late", "z-early"), convertList(list, IotDeviceMessageDO::getId));
    }

    private void insertMessage(String id, Long ts, Long reportTime, String requestId, Boolean reply) {
        // ts 按微秒存储
        new JdbcTemplate(dataSource).update("INSERT INTO device_message (ts, device_id, id, report_time, request_id, reply)"
                + " VALUES (?, ?, ?, ?, ?, ?)", ts * 1000, DEVICE_ID, id, reportTime, requestId, reply);
    }

}
