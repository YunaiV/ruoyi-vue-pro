package cn.iocoder.yudao.module.trade.service.delivery;

import cn.iocoder.yudao.framework.common.exception.ErrorCode;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.trade.controller.admin.delivery.vo.expresstemplate.DeliveryExpressTemplateChargeSaveReqVO;
import cn.iocoder.yudao.module.trade.controller.admin.delivery.vo.expresstemplate.DeliveryExpressTemplateFreeSaveReqVO;
import cn.iocoder.yudao.module.trade.controller.admin.delivery.vo.expresstemplate.DeliveryExpressTemplateSaveReqVO;
import cn.iocoder.yudao.module.trade.dal.dataobject.delivery.DeliveryExpressTemplateChargeDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.delivery.DeliveryExpressTemplateDO;
import cn.iocoder.yudao.module.trade.dal.dataobject.delivery.DeliveryExpressTemplateFreeDO;
import cn.iocoder.yudao.module.trade.dal.mysql.delivery.DeliveryExpressTemplateChargeMapper;
import cn.iocoder.yudao.module.trade.dal.mysql.delivery.DeliveryExpressTemplateFreeMapper;
import cn.iocoder.yudao.module.trade.dal.mysql.delivery.DeliveryExpressTemplateMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;

import static cn.iocoder.yudao.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.iocoder.yudao.framework.test.core.util.AssertUtils.assertServiceException;
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.EXPRESS_TEMPLATE_NAME_DUPLICATE;
import static cn.iocoder.yudao.module.trade.enums.ErrorCodeConstants.EXPRESS_TEMPLATE_NOT_EXISTS;
import static java.util.Collections.singletonList;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link DeliveryExpressTemplateServiceImpl} 的单元测试类
 *
 * @author 芋道源码
 */
public class DeliveryExpressTemplateServiceImplTest extends BaseMockitoUnitTest {

    /**
     * 运费模板编号
     */
    private static final Long TEMPLATE_ID = 10L;

    @InjectMocks
    private DeliveryExpressTemplateServiceImpl expressTemplateService;

    @Mock
    private DeliveryExpressTemplateMapper expressTemplateMapper;
    @Mock
    private DeliveryExpressTemplateChargeMapper expressTemplateChargeMapper;
    @Mock
    private DeliveryExpressTemplateFreeMapper expressTemplateFreeMapper;

    @Test
    @SuppressWarnings("unchecked")
    public void testCreateDeliveryExpressTemplate_success() {
        // 准备参数：传入的编号应被忽略
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO().setId(999L)
                .setName("全国包邮").setChargeMode(1).setSort(1)
                .setCharges(Arrays.asList(buildChargeReqVO(null, 1), buildChargeReqVO(null, 2)))
                .setFrees(singletonList(buildFreeReqVO(3)));
        // mock 方法（模拟自增主键：未指定编号时才分配）
        when(expressTemplateMapper.insert(any(DeliveryExpressTemplateDO.class))).thenAnswer(invocation -> {
            DeliveryExpressTemplateDO template = invocation.getArgument(0);
            if (template.getId() == null) {
                template.setId(TEMPLATE_ID);
            }
            return 1;
        });

        // 调用
        Long id = expressTemplateService.createDeliveryExpressTemplate(reqVO);
        // 断言：主表按新编号插入
        assertEquals(TEMPLATE_ID, id);
        ArgumentCaptor<DeliveryExpressTemplateDO> templateCaptor = ArgumentCaptor.forClass(DeliveryExpressTemplateDO.class);
        verify(expressTemplateMapper).insert(templateCaptor.capture());
        assertEquals("全国包邮", templateCaptor.getValue().getName());
        assertEquals(1, templateCaptor.getValue().getChargeMode());
        // 断言：计费子项挂到新模板，并带上计费方式
        ArgumentCaptor<Collection<DeliveryExpressTemplateChargeDO>> chargeCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(expressTemplateChargeMapper).insertBatch(chargeCaptor.capture());
        assertEquals(2, chargeCaptor.getValue().size());
        chargeCaptor.getValue().forEach(charge -> {
            assertEquals(TEMPLATE_ID, charge.getTemplateId());
            assertEquals(1, charge.getChargeMode());
        });
        // 断言：包邮子项挂到新模板
        ArgumentCaptor<Collection<DeliveryExpressTemplateFreeDO>> freeCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(expressTemplateFreeMapper).insertBatch(freeCaptor.capture());
        assertEquals(1, freeCaptor.getValue().size());
        assertEquals(TEMPLATE_ID, freeCaptor.getValue().iterator().next().getTemplateId());
    }

    @Test
    public void testCreateDeliveryExpressTemplate_withoutChildren() {
        // 准备参数：没有计费与包邮子项
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO()
                .setName("默认模板").setChargeMode(1).setSort(1);

        // 调用
        expressTemplateService.createDeliveryExpressTemplate(reqVO);
        // 断言：只插主表
        verify(expressTemplateMapper).insert(any(DeliveryExpressTemplateDO.class));
        verify(expressTemplateChargeMapper, never()).insertBatch(any());
        verify(expressTemplateFreeMapper, never()).insertBatch(any());
    }

    @Test
    public void testCreateDeliveryExpressTemplate_nameDuplicate() {
        // 准备参数
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO()
                .setName("全国包邮").setChargeMode(1).setSort(1);
        // mock 方法（同名模板已存在）
        when(expressTemplateMapper.selectByName(eq("全国包邮")))
                .thenReturn(new DeliveryExpressTemplateDO().setId(TEMPLATE_ID).setName("全国包邮"));

        // 调用，并断言异常
        assertServiceException(() -> expressTemplateService.createDeliveryExpressTemplate(reqVO),
                EXPRESS_TEMPLATE_NAME_DUPLICATE);
        // 断言：未落库
        verify(expressTemplateMapper, never()).insert(any(DeliveryExpressTemplateDO.class));
        verify(expressTemplateChargeMapper, never()).insertBatch(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    public void testUpdateDeliveryExpressTemplate_success() {
        // 准备参数：计费改为按重量；计费子项保留 1、新增一项、移除 2；包邮子项换成一项新的
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO().setId(TEMPLATE_ID)
                .setName("全国包邮").setChargeMode(2).setSort(2)
                .setCharges(Arrays.asList(buildChargeReqVO(1L, 1), buildChargeReqVO(null, 2)))
                .setFrees(singletonList(buildFreeReqVO(3)));
        // mock 方法（模板存在，名称未被其它模板占用）
        when(expressTemplateMapper.selectById(eq(TEMPLATE_ID)))
                .thenReturn(new DeliveryExpressTemplateDO().setId(TEMPLATE_ID).setName("全国包邮"));
        when(expressTemplateMapper.selectByName(eq("全国包邮")))
                .thenReturn(new DeliveryExpressTemplateDO().setId(TEMPLATE_ID).setName("全国包邮"));
        // mock 方法（原计费子项 1、2，原包邮子项 3、4）
        when(expressTemplateChargeMapper.selectListByTemplateId(eq(TEMPLATE_ID))).thenReturn(Arrays.asList(
                new DeliveryExpressTemplateChargeDO().setId(1L).setTemplateId(TEMPLATE_ID).setChargeMode(1),
                new DeliveryExpressTemplateChargeDO().setId(2L).setTemplateId(TEMPLATE_ID).setChargeMode(1)));
        when(expressTemplateFreeMapper.selectListByTemplateId(eq(TEMPLATE_ID))).thenReturn(Arrays.asList(
                new DeliveryExpressTemplateFreeDO().setId(3L).setTemplateId(TEMPLATE_ID),
                new DeliveryExpressTemplateFreeDO().setId(4L).setTemplateId(TEMPLATE_ID)));

        // 调用
        expressTemplateService.updateDeliveryExpressTemplate(reqVO);
        // 断言：计费子项，无编号的新增
        ArgumentCaptor<Collection<DeliveryExpressTemplateChargeDO>> chargeInsertCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(expressTemplateChargeMapper).insertBatch(chargeInsertCaptor.capture());
        List<DeliveryExpressTemplateChargeDO> chargeInsertList = new ArrayList<>(chargeInsertCaptor.getValue());
        assertEquals(1, chargeInsertList.size());
        assertNull(chargeInsertList.get(0).getId());
        assertEquals(TEMPLATE_ID, chargeInsertList.get(0).getTemplateId());
        assertEquals(2, chargeInsertList.get(0).getChargeMode());
        assertEquals(2, chargeInsertList.get(0).getStartPrice());
        // 断言：计费子项，编号匹配的更新，并改为新的计费方式
        ArgumentCaptor<Collection<DeliveryExpressTemplateChargeDO>> chargeUpdateCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(expressTemplateChargeMapper).updateBatch(chargeUpdateCaptor.capture());
        List<DeliveryExpressTemplateChargeDO> chargeUpdateList = new ArrayList<>(chargeUpdateCaptor.getValue());
        assertEquals(1, chargeUpdateList.size());
        assertEquals(1L, chargeUpdateList.get(0).getId());
        assertEquals(2, chargeUpdateList.get(0).getChargeMode());
        assertEquals(1, chargeUpdateList.get(0).getStartPrice());
        // 断言：计费子项，不再提交的删除
        verify(expressTemplateChargeMapper).deleteByIds(eq(singletonList(2L)));
        // 断言：包邮子项请求不带编号，旧子项全部删除、新子项全部新增，不走更新
        ArgumentCaptor<Collection<DeliveryExpressTemplateFreeDO>> freeInsertCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(expressTemplateFreeMapper).insertBatch(freeInsertCaptor.capture());
        List<DeliveryExpressTemplateFreeDO> freeInsertList = new ArrayList<>(freeInsertCaptor.getValue());
        assertEquals(1, freeInsertList.size());
        assertNull(freeInsertList.get(0).getId());
        assertEquals(TEMPLATE_ID, freeInsertList.get(0).getTemplateId());
        assertEquals(3, freeInsertList.get(0).getFreeCount());
        verify(expressTemplateFreeMapper, never()).updateBatch(any(Collection.class));
        ArgumentCaptor<Collection<Long>> freeDeleteCaptor = ArgumentCaptor.forClass(Collection.class);
        verify(expressTemplateFreeMapper).deleteByIds(freeDeleteCaptor.capture());
        assertEquals(new HashSet<>(Arrays.asList(3L, 4L)), new HashSet<>(freeDeleteCaptor.getValue()));
        // 断言：主表更新
        ArgumentCaptor<DeliveryExpressTemplateDO> templateCaptor = ArgumentCaptor.forClass(DeliveryExpressTemplateDO.class);
        verify(expressTemplateMapper).updateById(templateCaptor.capture());
        assertEquals(TEMPLATE_ID, templateCaptor.getValue().getId());
        assertEquals(2, templateCaptor.getValue().getChargeMode());
        assertEquals(2, templateCaptor.getValue().getSort());
    }

    @Test
    public void testUpdateDeliveryExpressTemplate_childrenUnchanged() {
        // 准备参数：计费子项原样提交，不提交包邮子项
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO().setId(TEMPLATE_ID)
                .setName("全国包邮").setChargeMode(1).setSort(1)
                .setCharges(singletonList(buildChargeReqVO(1L, 1)));
        // mock 方法（模板存在，名称未被占用）
        when(expressTemplateMapper.selectById(eq(TEMPLATE_ID)))
                .thenReturn(new DeliveryExpressTemplateDO().setId(TEMPLATE_ID));
        // mock 方法（原计费子项 1，原无包邮子项）
        when(expressTemplateChargeMapper.selectListByTemplateId(eq(TEMPLATE_ID))).thenReturn(singletonList(
                new DeliveryExpressTemplateChargeDO().setId(1L).setTemplateId(TEMPLATE_ID).setChargeMode(1)));

        // 调用
        expressTemplateService.updateDeliveryExpressTemplate(reqVO);
        // 断言：计费子项只更新，不新增、不删除
        verify(expressTemplateChargeMapper).updateBatch(any(Collection.class));
        verify(expressTemplateChargeMapper, never()).insertBatch(any());
        verify(expressTemplateChargeMapper, never()).deleteByIds(any());
        // 断言：包邮子项无变化
        verify(expressTemplateFreeMapper, never()).insertBatch(any());
        verify(expressTemplateFreeMapper, never()).updateBatch(any(Collection.class));
        verify(expressTemplateFreeMapper, never()).deleteByIds(any());
        verify(expressTemplateMapper).updateById(any(DeliveryExpressTemplateDO.class));
    }

    @Test
    public void testUpdateDeliveryExpressTemplate_idNull() {
        // 准备参数
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO()
                .setName("全国包邮").setChargeMode(1).setSort(1);

        // 调用，并断言异常
        assertServiceException(() -> expressTemplateService.updateDeliveryExpressTemplate(reqVO),
                new ErrorCode(BAD_REQUEST.getCode(), "编号不能为空"));
        // 断言：未查询也未更新
        verify(expressTemplateMapper, never()).selectById(any());
        verify(expressTemplateMapper, never()).updateById(any(DeliveryExpressTemplateDO.class));
    }

    @Test
    public void testUpdateDeliveryExpressTemplate_notExists() {
        // 准备参数
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO().setId(TEMPLATE_ID)
                .setName("全国包邮").setChargeMode(1).setSort(1);

        // 调用，并断言异常
        assertServiceException(() -> expressTemplateService.updateDeliveryExpressTemplate(reqVO),
                EXPRESS_TEMPLATE_NOT_EXISTS);
        // 断言：未更新
        verify(expressTemplateMapper, never()).updateById(any(DeliveryExpressTemplateDO.class));
        verify(expressTemplateChargeMapper, never()).selectListByTemplateId(anyLong());
    }

    @Test
    public void testUpdateDeliveryExpressTemplate_nameDuplicate() {
        // 准备参数：改成其它模板的名称
        DeliveryExpressTemplateSaveReqVO reqVO = new DeliveryExpressTemplateSaveReqVO().setId(TEMPLATE_ID)
                .setName("偏远地区").setChargeMode(1).setSort(1)
                .setCharges(singletonList(buildChargeReqVO(null, 1)));
        // mock 方法（模板存在，名称被模板 20 占用）
        when(expressTemplateMapper.selectById(eq(TEMPLATE_ID)))
                .thenReturn(new DeliveryExpressTemplateDO().setId(TEMPLATE_ID).setName("全国包邮"));
        when(expressTemplateMapper.selectByName(eq("偏远地区")))
                .thenReturn(new DeliveryExpressTemplateDO().setId(20L).setName("偏远地区"));

        // 调用，并断言异常
        assertServiceException(() -> expressTemplateService.updateDeliveryExpressTemplate(reqVO),
                EXPRESS_TEMPLATE_NAME_DUPLICATE);
        // 断言：主表与子项都未变更
        verify(expressTemplateMapper, never()).updateById(any(DeliveryExpressTemplateDO.class));
        verify(expressTemplateChargeMapper, never()).insertBatch(any());
        verify(expressTemplateFreeMapper, never()).insertBatch(any());
    }

    @Test
    public void testDeleteDeliveryExpressTemplate_success() {
        // mock 方法
        when(expressTemplateMapper.selectById(eq(TEMPLATE_ID)))
                .thenReturn(new DeliveryExpressTemplateDO().setId(TEMPLATE_ID));

        // 调用
        expressTemplateService.deleteDeliveryExpressTemplate(TEMPLATE_ID);
        // 断言：主表与两类子项一起删除
        verify(expressTemplateMapper).deleteById(eq(TEMPLATE_ID));
        verify(expressTemplateChargeMapper).deleteListByTemplateId(eq(TEMPLATE_ID));
        verify(expressTemplateFreeMapper).deleteListByTemplateId(eq(TEMPLATE_ID));
    }

    @Test
    public void testDeleteDeliveryExpressTemplate_notExists() {
        // 调用，并断言异常
        assertServiceException(() -> expressTemplateService.deleteDeliveryExpressTemplate(TEMPLATE_ID),
                EXPRESS_TEMPLATE_NOT_EXISTS);
        // 断言：未删除
        verify(expressTemplateMapper, never()).deleteById(anyLong());
        verify(expressTemplateChargeMapper, never()).deleteListByTemplateId(anyLong());
    }

    /**
     * 构建计费子项请求
     *
     * @param id         计费子项编号，为空表示新增
     * @param startPrice 起步价，用于区分子项
     * @return 计费子项请求
     */
    private static DeliveryExpressTemplateChargeSaveReqVO buildChargeReqVO(Long id, Integer startPrice) {
        return new DeliveryExpressTemplateChargeSaveReqVO().setId(id).setAreaIds(singletonList(110000))
                .setStartCount(1.0).setStartPrice(startPrice).setExtraCount(1.0).setExtraPrice(100);
    }

    /**
     * 构建包邮子项请求
     *
     * @param freeCount 包邮件数，用于区分子项
     * @return 包邮子项请求
     */
    private static DeliveryExpressTemplateFreeSaveReqVO buildFreeReqVO(Integer freeCount) {
        return new DeliveryExpressTemplateFreeSaveReqVO().setAreaIds(singletonList(110000))
                .setFreePrice(5000).setFreeCount(freeCount);
    }

}
