package cn.iocoder.yudao.module.mes.service.pro.card;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.card.vo.process.MesProCardProcessSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.card.MesProCardProcessDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.card.MesProCardProcessMapper;
import cn.iocoder.yudao.module.mes.service.pro.process.MesProProcessService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_CARD_NOT_PREPARE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.PRO_CARD_PROCESS_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * {@link MesProCardProcessServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
@Import(MesProCardProcessServiceImpl.class)
public class MesProCardProcessServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesProCardProcessServiceImpl cardProcessService;

    @Resource
    private MesProCardProcessMapper cardProcessMapper;

    @MockitoBean
    private MesProCardService cardService;
    @MockitoBean
    private MesProProcessService processService;

    @Test
    public void testUpdateCardProcess_keepCard() {
        // mock 数据（工序记录属于流转卡 1）
        MesProCardProcessDO dbCardProcess = insertCardProcess();
        // 准备参数：传入另一张流转卡
        MesProCardProcessSaveReqVO reqVO = new MesProCardProcessSaveReqVO().setId(dbCardProcess.getId())
                .setCardId(2L).setProcessId(12L).setSort(2);

        // 调用
        cardProcessService.updateCardProcess(reqVO);
        // 断言：按原流转卡校验
        verify(cardService).validateCardExistsAndPrepare(1L);
        // 断言：流转卡不变，其它字段已更新
        MesProCardProcessDO cardProcess = cardProcessMapper.selectById(dbCardProcess.getId());
        assertEquals(1L, cardProcess.getCardId());
        assertEquals(12L, cardProcess.getProcessId());
        assertEquals(2, cardProcess.getSort());
    }

    @Test
    public void testUpdateCardProcess_cardNotPrepare() {
        // mock 数据（工序记录属于流转卡 1）
        MesProCardProcessDO dbCardProcess = insertCardProcess();
        // 准备参数：传入另一张可编辑的流转卡
        MesProCardProcessSaveReqVO reqVO = new MesProCardProcessSaveReqVO().setId(dbCardProcess.getId())
                .setCardId(2L).setProcessId(12L).setSort(2);
        // mock 方法（原流转卡不是草稿状态）
        doThrow(exception(PRO_CARD_NOT_PREPARE)).when(cardService).validateCardExistsAndPrepare(1L);

        // 调用，并断言异常
        assertServiceException(() -> cardProcessService.updateCardProcess(reqVO), PRO_CARD_NOT_PREPARE);
        // 断言：工序记录未被修改
        MesProCardProcessDO cardProcess = cardProcessMapper.selectById(dbCardProcess.getId());
        assertEquals(1L, cardProcess.getCardId());
        assertEquals(11L, cardProcess.getProcessId());
        assertEquals(1, cardProcess.getSort());
    }

    @Test
    public void testUpdateCardProcess_notExists() {
        // 准备参数
        MesProCardProcessSaveReqVO reqVO = new MesProCardProcessSaveReqVO().setId(1L).setCardId(2L);

        // 调用，并断言异常
        assertServiceException(() -> cardProcessService.updateCardProcess(reqVO), PRO_CARD_PROCESS_NOT_EXISTS);
    }

    private MesProCardProcessDO insertCardProcess() {
        MesProCardProcessDO cardProcess = new MesProCardProcessDO().setCardId(1L).setProcessId(11L).setSort(1);
        cardProcessMapper.insert(cardProcess);
        return cardProcess;
    }

}
