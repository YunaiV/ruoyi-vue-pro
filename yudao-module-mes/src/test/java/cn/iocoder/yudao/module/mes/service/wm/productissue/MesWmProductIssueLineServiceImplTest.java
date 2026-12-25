package cn.iocoder.yudao.module.mes.service.wm.productissue;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.productissue.vo.line.MesWmProductIssueLineSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderBomDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productissue.MesWmProductIssueDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.productissue.MesWmProductIssueLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.productissue.MesWmProductIssueLineMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.workorder.MesProWorkOrderBomService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.util.Collections;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_LINE_ITEM_NOT_IN_BOM;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_PRODUCT_ISSUE_STATUS_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmProductIssueLineServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesWmProductIssueLineServiceImpl.class)
public class MesWmProductIssueLineServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesWmProductIssueLineServiceImpl productIssueLineService;

    @Resource
    private MesWmProductIssueLineMapper productIssueLineMapper;

    @MockitoBean
    private MesWmProductIssueService issueService;
    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesProWorkOrderBomService workOrderBomService;
    @MockitoBean
    private MesWmProductIssueDetailService issueDetailService;

    @Test
    public void testUpdateProductIssueLine_keepIssue() {
        // mock 数据（行属于领料单 1）
        MesWmProductIssueLineDO dbLine = insertLine();
        // 准备参数：传入另一张领料单
        MesWmProductIssueLineSaveReqVO reqVO = createReqVO(dbLine.getId());
        // mock 方法（物料 12 只在原领料单的工单 BOM 中）
        mockIssueBom(1L, 101L, 12L);
        mockIssueBom(2L, 102L, 99L);

        // 调用
        productIssueLineService.updateProductIssueLine(reqVO);
        // 断言：按原领料单校验
        verify(issueService).validateProductIssueExistsAndPrepare(1L);
        // 断言：领料单不变，其它字段已更新
        MesWmProductIssueLineDO line = productIssueLineMapper.selectById(dbLine.getId());
        assertEquals(1L, line.getIssueId());
        assertEquals(12L, line.getItemId());
        assertEquals(0, new BigDecimal("6").compareTo(line.getQuantity()));
    }

    @Test
    public void testUpdateProductIssueLine_issueNotPrepare() {
        // mock 数据（行属于领料单 1）
        MesWmProductIssueLineDO dbLine = insertLine();
        // 准备参数：传入另一张可编辑的领料单
        MesWmProductIssueLineSaveReqVO reqVO = createReqVO(dbLine.getId());
        // mock 方法（原领料单不是草稿状态，物料 12 在两张领料单的工单 BOM 中）
        when(issueService.validateProductIssueExistsAndPrepare(1L))
                .thenThrow(exception(WM_PRODUCT_ISSUE_STATUS_INVALID));
        mockIssueBom(1L, 101L, 12L);
        mockIssueBom(2L, 102L, 12L);

        // 调用，并断言异常
        assertServiceException(() -> productIssueLineService.updateProductIssueLine(reqVO),
                WM_PRODUCT_ISSUE_STATUS_INVALID);
        // 断言：行未被修改
        assertLineUnchanged(dbLine.getId());
    }

    @Test
    public void testUpdateProductIssueLine_itemNotInBom() {
        // mock 数据（行属于领料单 1）
        MesWmProductIssueLineDO dbLine = insertLine();
        // 准备参数：传入另一张领料单
        MesWmProductIssueLineSaveReqVO reqVO = createReqVO(dbLine.getId());
        // mock 方法（物料 12 只在传入领料单的工单 BOM 中）
        mockIssueBom(1L, 101L, 99L);
        mockIssueBom(2L, 102L, 12L);

        // 调用，并断言异常
        assertServiceException(() -> productIssueLineService.updateProductIssueLine(reqVO),
                WM_PRODUCT_ISSUE_LINE_ITEM_NOT_IN_BOM);
        // 断言：行未被修改
        assertLineUnchanged(dbLine.getId());
    }

    private MesWmProductIssueLineDO insertLine() {
        MesWmProductIssueLineDO line = new MesWmProductIssueLineDO().setIssueId(1L).setItemId(11L)
                .setQuantity(new BigDecimal("5"));
        productIssueLineMapper.insert(line);
        return line;
    }

    private static MesWmProductIssueLineSaveReqVO createReqVO(Long id) {
        return new MesWmProductIssueLineSaveReqVO().setId(id).setIssueId(2L).setItemId(12L)
                .setQuantity(new BigDecimal("6"));
    }

    private void mockIssueBom(Long issueId, Long workOrderId, Long itemId) {
        when(issueService.validateProductIssueExists(issueId))
                .thenReturn(new MesWmProductIssueDO().setId(issueId).setWorkOrderId(workOrderId));
        when(workOrderBomService.getWorkOrderBomListByWorkOrderId(workOrderId))
                .thenReturn(Collections.singletonList(new MesProWorkOrderBomDO().setItemId(itemId)));
    }

    private void assertLineUnchanged(Long id) {
        MesWmProductIssueLineDO line = productIssueLineMapper.selectById(id);
        assertEquals(1L, line.getIssueId());
        assertEquals(11L, line.getItemId());
        assertEquals(0, new BigDecimal("5").compareTo(line.getQuantity()));
    }

}
