package cn.iocoder.yudao.module.crm.dal.mysql.permission;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsCustomerReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsPoolSummaryByDateRespVO;
import cn.iocoder.yudao.module.crm.controller.admin.statistics.vo.customer.CrmStatisticsPoolSummaryByUserRespVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.permission.CrmOwnerRecordDO;
import cn.iocoder.yudao.module.crm.enums.common.CrmBizTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link CrmOwnerRecordMapper} 的单元测试类
 *
 * @author 芋道源码
 */
public class CrmOwnerRecordMapperTest extends BaseDbUnitTest {

    @Resource
    private CrmOwnerRecordMapper ownerRecordMapper;

    @Test
    public void testSelectPoolCustomerCountByUser() {
        // mock 数据：用户 100 放入公海 2 次、领取 1 次；用户 200 放入公海 1 次；用户 300 不在统计范围
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, 100L, null);
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, 100L, null);
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, null, 100L);
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, 200L, null);
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, 300L, null);
        // mock 数据：不是客户的负责人变更、负责人之间的转移，不统计
        insertOwnerRecord(CrmBizTypeEnum.CRM_CLUE, 100L, null);
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, 100L, 200L);
        // 准备参数
        CrmStatisticsCustomerReqVO reqVO = buildReqVO();

        // 调用
        List<CrmStatisticsPoolSummaryByUserRespVO> putList = ownerRecordMapper.selectPoolCustomerPutCountByUser(reqVO);
        List<CrmStatisticsPoolSummaryByUserRespVO> takeList = ownerRecordMapper.selectPoolCustomerTakeCountByUser(reqVO);
        // 断言：放入公海按变更前负责人统计
        assertEquals(2, putList.size());
        assertEquals(2, findByUser(putList, 100L).getCustomerPutCount());
        assertEquals(1, findByUser(putList, 200L).getCustomerPutCount());
        // 断言：领取公海按变更后负责人统计
        assertEquals(1, takeList.size());
        assertEquals(1, findByUser(takeList, 100L).getCustomerTakeCount());
    }

    @Test
    public void testSelectPoolCustomerCountByDate() {
        // mock 数据：用户 100 放入公海 2 次、领取 1 次
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, 100L, null);
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, 100L, null);
        insertOwnerRecord(CrmBizTypeEnum.CRM_CUSTOMER, null, 100L);
        // 准备参数
        CrmStatisticsCustomerReqVO reqVO = buildReqVO();

        // 调用
        List<CrmStatisticsPoolSummaryByDateRespVO> putList = ownerRecordMapper.selectPoolCustomerPutCountByDate(reqVO);
        List<CrmStatisticsPoolSummaryByDateRespVO> takeList = ownerRecordMapper.selectPoolCustomerTakeCountByDate(reqVO);
        // 断言：都落在今天
        String today = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"));
        assertEquals(1, putList.size());
        assertEquals(today, putList.get(0).getTime());
        assertEquals(2, putList.get(0).getCustomerPutCount());
        assertEquals(1, takeList.size());
        assertEquals(today, takeList.get(0).getTime());
        assertEquals(1, takeList.get(0).getCustomerTakeCount());
    }

    private static CrmStatisticsCustomerReqVO buildReqVO() {
        return new CrmStatisticsCustomerReqVO().setUserIds(Arrays.asList(100L, 200L))
                .setTimes(new LocalDateTime[]{LocalDateTime.now().minusDays(1), LocalDateTime.now().plusDays(1)});
    }

    private static CrmStatisticsPoolSummaryByUserRespVO findByUser(List<CrmStatisticsPoolSummaryByUserRespVO> list, Long userId) {
        return list.stream().filter(item -> userId.equals(item.getOwnerUserId())).findFirst().orElse(null);
    }

    private void insertOwnerRecord(CrmBizTypeEnum bizType, Long preOwnerUserId, Long postOwnerUserId) {
        ownerRecordMapper.insert(new CrmOwnerRecordDO().setBizType(bizType.getType()).setBizId(1L)
                .setPreOwnerUserId(preOwnerUserId).setPostOwnerUserId(postOwnerUserId));
    }

}
