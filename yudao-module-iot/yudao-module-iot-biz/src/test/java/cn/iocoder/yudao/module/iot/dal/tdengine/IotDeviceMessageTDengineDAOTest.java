package cn.iocoder.yudao.module.iot.dal.tdengine;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.iot.controller.admin.device.vo.message.IotDeviceMessagePageReqVO;
import cn.iocoder.yudao.module.iot.dal.dataobject.device.IotDeviceMessageDO;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import javax.sql.DataSource;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link IotDeviceMessageTDengineDAO} 的单元测试
 *
 * Service 的用例 Mock 了存储 DAO，验证不了查询顺序，所以在这里用 H2 执行 Mapper XML 中的标准查询。
 * 建表、写入是 TDengine 方言，H2 无法执行，不在覆盖范围内
 *
 * @author 芋道源码
 */
@Import(IotDeviceMessageTDengineDAO.class)
public class IotDeviceMessageTDengineDAOTest extends BaseDbUnitTest {

    private static final Long DEVICE_ID = 1L;

    @Resource
    private IotDeviceMessageTDengineDAO deviceMessageDAO;

    @Resource
    private DataSource dataSource;

    @Test
    public void testSelectPage_sameTs() {
        // mock 数据：同一毫秒写入上报、回复，上报的 id 更大
        insertMessage("z-post", 1000L, 800L, "r1", false);
        insertMessage("a-reply", 1000L, 900L, "r1", true);
        // mock 数据：ts、reportTime 都相同
        insertMessage("b-same", 1000L, 700L, "r2", false);
        insertMessage("c-same", 1000L, 700L, "r3", false);
        // mock 数据：ts 更晚，但是 reportTime 更早
        insertMessage("a-latest", 2000L, 100L, "r4", false);

        // 调用
        PageResult<IotDeviceMessageDO> page1 = deviceMessageDAO.selectPage(buildPageReqVO(1));
        PageResult<IotDeviceMessageDO> page2 = deviceMessageDAO.selectPage(buildPageReqVO(2));
        PageResult<IotDeviceMessageDO> page3 = deviceMessageDAO.selectPage(buildPageReqVO(3));
        // 断言：先按 ts，再按 reportTime，最后按 id 倒序，跨页不重复、不遗漏
        assertEquals(5L, page1.getTotal());
        assertEquals(Arrays.asList("a-latest", "a-reply"), convertList(page1.getList(), IotDeviceMessageDO::getId));
        assertEquals(Arrays.asList("z-post", "c-same"), convertList(page2.getList(), IotDeviceMessageDO::getId));
        assertEquals(Collections.singletonList("b-same"), convertList(page3.getList(), IotDeviceMessageDO::getId));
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
        List<IotDeviceMessageDO> list = deviceMessageDAO.selectListByRequestIdsAndReply(
                DEVICE_ID, Collections.singletonList("r1"), true);
        // 断言：较晚的回复在前，消息对分页取每个请求的第一条回复
        assertEquals(Arrays.asList("a-late", "z-early"), convertList(list, IotDeviceMessageDO::getId));
    }

    private void insertMessage(String id, Long ts, Long reportTime, String requestId, Boolean reply) {
        new JdbcTemplate(dataSource).update("INSERT INTO device_message_1 (ts, id, report_time, request_id, reply)"
                + " VALUES (?, ?, ?, ?, ?)", ts, id, reportTime, requestId, reply);
    }

    private static IotDeviceMessagePageReqVO buildPageReqVO(Integer pageNo) {
        IotDeviceMessagePageReqVO reqVO = new IotDeviceMessagePageReqVO();
        reqVO.setDeviceId(DEVICE_ID);
        reqVO.setPageNo(pageNo);
        reqVO.setPageSize(2);
        return reqVO;
    }

}
