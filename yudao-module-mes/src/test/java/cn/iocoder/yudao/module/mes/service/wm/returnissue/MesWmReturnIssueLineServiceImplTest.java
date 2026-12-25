package cn.iocoder.yudao.module.mes.service.wm.returnissue;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.wm.returnissue.vo.line.MesWmReturnIssueLineSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnissue.MesWmReturnIssueDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.wm.returnissue.MesWmReturnIssueLineDO;
import cn.iocoder.yudao.module.mes.dal.mysql.wm.returnissue.MesWmReturnIssueLineMapper;
import cn.iocoder.yudao.module.mes.enums.qc.MesQcCheckResultEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmQualityStatusEnum;
import cn.iocoder.yudao.module.mes.enums.wm.MesWmReturnIssueTypeEnum;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;

import java.math.BigDecimal;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.WM_RETURN_ISSUE_NOT_PREPARE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.when;

/**
 * {@link MesWmReturnIssueLineServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesWmReturnIssueLineServiceImpl.class)
public class MesWmReturnIssueLineServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesWmReturnIssueLineServiceImpl returnIssueLineService;

    @Resource
    private MesWmReturnIssueLineMapper returnIssueLineMapper;

    @MockitoBean
    private MesWmReturnIssueService issueService;

    @MockitoBean
    private MesMdItemService itemService;

    @Test
    public void testUpdateReturnIssueLine_keepIssue() {
        // mock 数据（行属于退料单 1）
        MesWmReturnIssueLineDO dbLine = insertLine();
        // 准备参数：传入另一张退料单
        MesWmReturnIssueLineSaveReqVO reqVO = createReqVO(dbLine.getId());
        // mock 方法（原退料单是余料退料，传入的是不良退料）
        when(issueService.validateReturnIssueExistsAndPrepare(1L)).thenReturn(new MesWmReturnIssueDO().setId(1L)
                .setType(MesWmReturnIssueTypeEnum.REMAINDER.getType()));
        when(issueService.validateReturnIssueExistsAndPrepare(2L)).thenReturn(new MesWmReturnIssueDO().setId(2L)
                .setType(MesWmReturnIssueTypeEnum.DEFECTIVE.getType()));

        // 调用
        returnIssueLineService.updateReturnIssueLine(reqVO);
        // 断言：退料单不变，其它字段已更新
        MesWmReturnIssueLineDO line = returnIssueLineMapper.selectById(dbLine.getId());
        assertEquals(1L, line.getIssueId());
        assertEquals(12L, line.getItemId());
        assertEquals(0, new BigDecimal("6").compareTo(line.getQuantity()));
        // 断言：质量状态按原退料单的类型计算
        assertEquals(MesWmQualityStatusEnum.PASS.getStatus(), line.getQualityStatus());
    }

    @Test
    public void testUpdateReturnIssueLine_issueNotPrepare() {
        // mock 数据（行属于退料单 1）
        MesWmReturnIssueLineDO dbLine = insertLine();
        // 准备参数：传入另一张可编辑的退料单
        MesWmReturnIssueLineSaveReqVO reqVO = createReqVO(dbLine.getId());
        // mock 方法（原退料单不是草稿状态，传入的退料单可编辑）
        when(issueService.validateReturnIssueExistsAndPrepare(1L)).thenThrow(exception(WM_RETURN_ISSUE_NOT_PREPARE));
        when(issueService.validateReturnIssueExistsAndPrepare(2L)).thenReturn(new MesWmReturnIssueDO().setId(2L)
                .setType(MesWmReturnIssueTypeEnum.REMAINDER.getType()));

        // 调用，并断言异常
        assertServiceException(() -> returnIssueLineService.updateReturnIssueLine(reqVO), WM_RETURN_ISSUE_NOT_PREPARE);
        // 断言：行未被修改
        MesWmReturnIssueLineDO line = returnIssueLineMapper.selectById(dbLine.getId());
        assertEquals(1L, line.getIssueId());
        assertEquals(11L, line.getItemId());
        assertEquals(0, new BigDecimal("5").compareTo(line.getQuantity()));
        assertEquals(MesWmQualityStatusEnum.FAIL.getStatus(), line.getQualityStatus());
    }

    @Test
    public void testUpdateReturnIssueLineWhenRqcFinish_allPass() {
        // 准备参数：全部合格
        Integer checkResult = MesQcCheckResultEnum.PASS.getType();
        BigDecimal qualifiedQty = new BigDecimal("100");
        BigDecimal unqualifiedQty = BigDecimal.ZERO;
        // mock 数据
        MesWmReturnIssueLineDO lineDO = randomPojo(MesWmReturnIssueLineDO.class, o -> o.setQuantity(qualifiedQty));
        returnIssueLineMapper.insert(lineDO);

        // 调用（sourceDocId 传 null 不联动主表状态）
        returnIssueLineService.updateReturnIssueLineWhenRqcFinish(
                lineDO.getId(), null, checkResult, qualifiedQty, unqualifiedQty);
        // 断言：验证质量状态更新为合格
        MesWmReturnIssueLineDO updateLine = returnIssueLineMapper.selectById(lineDO.getId());
        assertEquals(MesWmQualityStatusEnum.PASS.getStatus(), updateLine.getQualityStatus());
    }

    @Test
    public void testUpdateReturnIssueLineWhenRqcFinish_allFail() {
        // 准备参数：全部不合格
        Integer checkResult = MesQcCheckResultEnum.FAIL.getType();
        BigDecimal qualifiedQty = BigDecimal.ZERO;
        BigDecimal unqualifiedQty = new BigDecimal("100");
        // mock 数据
        MesWmReturnIssueLineDO lineDO = randomPojo(MesWmReturnIssueLineDO.class, o -> o.setQuantity(unqualifiedQty));
        returnIssueLineMapper.insert(lineDO);

        // 调用
        returnIssueLineService.updateReturnIssueLineWhenRqcFinish(
                lineDO.getId(), null, checkResult, qualifiedQty, unqualifiedQty);
        // 断言：验证质量状态更新为不合格
        MesWmReturnIssueLineDO updateLine = returnIssueLineMapper.selectById(lineDO.getId());
        assertEquals(MesWmQualityStatusEnum.FAIL.getStatus(), updateLine.getQualityStatus());
    }

    @Test
    public void testUpdateReturnIssueLineWhenRqcFinish_partialSplit() {
        // 准备参数：部分合格部分不合格，触发行拆分
        Integer checkResult = MesQcCheckResultEnum.PASS.getType();
        BigDecimal qualifiedQty = new BigDecimal("80");
        BigDecimal unqualifiedQty = new BigDecimal("20");
        // mock 数据
        MesWmReturnIssueLineDO lineDO = randomPojo(MesWmReturnIssueLineDO.class, o ->
                o.setQuantity(new BigDecimal("100")));
        returnIssueLineMapper.insert(lineDO);

        // 调用
        returnIssueLineService.updateReturnIssueLineWhenRqcFinish(
                lineDO.getId(), null, checkResult, qualifiedQty, unqualifiedQty);
        // 断言：原行变为合格，数量调整为合格数量
        MesWmReturnIssueLineDO originalLine = returnIssueLineMapper.selectById(lineDO.getId());
        assertEquals(MesWmQualityStatusEnum.PASS.getStatus(), originalLine.getQualityStatus());
        assertEquals(0, qualifiedQty.compareTo(originalLine.getQuantity()));

        // 断言：新增了一行不合格品
        List<MesWmReturnIssueLineDO> allLines = returnIssueLineMapper.selectListByIssueId(lineDO.getIssueId());
        assertEquals(2, allLines.size());
        MesWmReturnIssueLineDO newLine = allLines.stream()
                .filter(l -> !l.getId().equals(lineDO.getId()))
                .findFirst().orElse(null);
        assertNotNull(newLine);
        assertEquals(MesWmQualityStatusEnum.FAIL.getStatus(), newLine.getQualityStatus());
        assertEquals(0, unqualifiedQty.compareTo(newLine.getQuantity()));
    }

    private MesWmReturnIssueLineDO insertLine() {
        MesWmReturnIssueLineDO line = new MesWmReturnIssueLineDO().setIssueId(1L).setItemId(11L)
                .setQuantity(new BigDecimal("5")).setRqcCheckFlag(false)
                .setQualityStatus(MesWmQualityStatusEnum.FAIL.getStatus());
        returnIssueLineMapper.insert(line);
        return line;
    }

    private static MesWmReturnIssueLineSaveReqVO createReqVO(Long id) {
        return new MesWmReturnIssueLineSaveReqVO().setId(id).setIssueId(2L).setItemId(12L)
                .setQuantity(new BigDecimal("6")).setRqcCheckFlag(false);
    }

}
