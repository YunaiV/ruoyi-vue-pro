package cn.iocoder.yudao.module.mes.service.md.unitmeasure;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.unitmeasure.MesMdUnitMeasureDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.unitmeasure.MesMdUnitMeasureMapper;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemService;
import cn.iocoder.yudao.module.mes.service.pro.task.MesProTaskIssueService;
import cn.iocoder.yudao.module.mes.service.qc.ipqc.MesQcIpqcLineService;
import cn.iocoder.yudao.module.mes.service.qc.iqc.MesQcIqcLineService;
import cn.iocoder.yudao.module.mes.service.qc.oqc.MesQcOqcLineService;
import cn.iocoder.yudao.module.mes.service.qc.rqc.MesQcRqcLineService;
import cn.iocoder.yudao.module.mes.service.qc.template.MesQcTemplateIndicatorService;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomLongId;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_UNIT_MEASURE_IS_DISABLE;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.MD_UNIT_MEASURE_NOT_EXISTS;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

/**
 * {@link MesMdUnitMeasureServiceImpl} 的单元测试
 *
 * @author 芋道源码
 */
@Import(MesMdUnitMeasureServiceImpl.class)
public class MesMdUnitMeasureServiceImplTest extends BaseDbUnitTest {

    @Resource
    private MesMdUnitMeasureServiceImpl unitMeasureService;

    @Resource
    private MesMdUnitMeasureMapper unitMeasureMapper;

    @MockitoBean
    private MesMdItemService itemService;
    @MockitoBean
    private MesProTaskIssueService taskIssueService;
    @MockitoBean
    private MesQcTemplateIndicatorService templateIndicatorService;
    @MockitoBean
    private MesQcIqcLineService iqcLineService;
    @MockitoBean
    private MesQcOqcLineService oqcLineService;
    @MockitoBean
    private MesQcIpqcLineService ipqcLineService;
    @MockitoBean
    private MesQcRqcLineService rqcLineService;

    @Test
    public void testValidateUnitMeasureExists_disable() {
        // mock 数据（已停用的计量单位）
        MesMdUnitMeasureDO unitMeasure = insertUnitMeasure(CommonStatusEnum.DISABLE);

        // 调用，并断言：只校验存在，不限制状态
        assertDoesNotThrow(() -> unitMeasureService.validateUnitMeasureExists(unitMeasure.getId()));
    }

    @Test
    public void testValidateUnitMeasureExists_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> unitMeasureService.validateUnitMeasureExists(id), MD_UNIT_MEASURE_NOT_EXISTS);
    }

    @Test
    public void testValidateUnitMeasureExistsAndEnable_success() {
        // mock 数据
        MesMdUnitMeasureDO unitMeasure = insertUnitMeasure(CommonStatusEnum.ENABLE);

        // 调用，并断言
        assertDoesNotThrow(() -> unitMeasureService.validateUnitMeasureExistsAndEnable(unitMeasure.getId()));
    }

    @Test
    public void testValidateUnitMeasureExistsAndEnable_disable() {
        // mock 数据
        MesMdUnitMeasureDO unitMeasure = insertUnitMeasure(CommonStatusEnum.DISABLE);

        // 调用，并断言异常
        assertServiceException(() -> unitMeasureService.validateUnitMeasureExistsAndEnable(unitMeasure.getId()),
                MD_UNIT_MEASURE_IS_DISABLE);
    }

    @Test
    public void testValidateUnitMeasureExistsAndEnable_notExists() {
        // 准备参数
        Long id = randomLongId();

        // 调用，并断言异常
        assertServiceException(() -> unitMeasureService.validateUnitMeasureExistsAndEnable(id),
                MD_UNIT_MEASURE_NOT_EXISTS);
    }

    private MesMdUnitMeasureDO insertUnitMeasure(CommonStatusEnum status) {
        MesMdUnitMeasureDO unitMeasure = new MesMdUnitMeasureDO().setCode("KG").setName("千克")
                .setPrimaryFlag(true).setStatus(status.getStatus());
        unitMeasureMapper.insert(unitMeasure);
        return unitMeasure;
    }

}
