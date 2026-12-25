package cn.iocoder.yudao.module.mes.service.tm.tool;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.mes.controller.admin.tm.tool.vo.MesTmToolPageReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.tm.tool.vo.MesTmToolSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.tm.tool.MesTmToolDO;
import cn.iocoder.yudao.module.mes.dal.mysql.tm.tool.MesTmToolMapper;
import cn.iocoder.yudao.module.mes.enums.tm.MesTmMaintenTypeEnum;
import cn.iocoder.yudao.module.mes.enums.wm.BarcodeBizTypeEnum;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import cn.iocoder.yudao.module.mes.service.wm.batch.MesWmBatchService;
import jakarta.annotation.Resource;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants.*;

/**
 * MES 工具台账 Service 实现类
 *
 * @author 芋道源码
 */
@Service
@Validated
public class MesTmToolServiceImpl implements MesTmToolService {

    @Resource
    private MesTmToolMapper toolMapper;

    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private MesTmToolTypeService toolTypeService;
    @Resource
    private MesWmBarcodeService barcodeService;
    @Resource
    @Lazy // 延迟加载，避免循环依赖
    private MesWmBatchService batchService;

    @Override
    public Long createTool(MesTmToolSaveReqVO createReqVO) {
        // 校验数据
        validateToolSaveData(null, createReqVO);

        // 插入
        MesTmToolDO tool = BeanUtils.toBean(createReqVO, MesTmToolDO.class);
        toolMapper.insert(tool);

        // 自动生成条码
        barcodeService.autoGenerateBarcode(BarcodeBizTypeEnum.TOOL.getValue(),
                tool.getId(), tool.getCode(), tool.getName());
        return tool.getId();
    }

    @Override
    public void updateTool(MesTmToolSaveReqVO updateReqVO) {
        // 1.1 校验存在
        validateToolExists(updateReqVO.getId());
        // 1.2 校验数据
        validateToolSaveData(updateReqVO.getId(), updateReqVO);

        // 2.1 保养类型互斥清理
        if (Objects.equals(updateReqVO.getMaintenType(), MesTmMaintenTypeEnum.REGULAR.getType())) {
            updateReqVO.setNextMaintenPeriod(null);
        } else if (Objects.equals(updateReqVO.getMaintenType(), MesTmMaintenTypeEnum.USAGE.getType())) {
            updateReqVO.setNextMaintenDate(null);
        }
        // 2.2 更新
        MesTmToolDO updateObj = BeanUtils.toBean(updateReqVO, MesTmToolDO.class);
        toolMapper.updateById(updateObj);
    }

    /**
     * 校验工具的保存数据：工具类型存在，编码唯一
     */
    @VisibleForTesting
    void validateToolSaveData(Long id, MesTmToolSaveReqVO reqVO) {
        // 校验工具类型存在
        toolTypeService.validateToolTypeExists(reqVO.getToolTypeId());
        // 校验编码唯一
        validateToolCodeUnique(id, reqVO.getCode());
    }

    @Override
    public void deleteTool(Long id) {
        // 校验存在
        validateToolExists(id);
        // 校验是否被批次引用
        if (batchService.getBatchCountByToolId(id) > 0) {
            throw exception(TM_TOOL_HAS_BATCH);
        }

        // 删除
        toolMapper.deleteById(id);
    }

    /**
     * 校验工具台账存在
     */
    @VisibleForTesting
    void validateToolExists(Long id) {
        if (toolMapper.selectById(id) == null) {
            throw exception(TM_TOOL_NOT_EXISTS);
        }
    }

    /**
     * 校验工具台账编码唯一；编码为空时不校验
     */
    @VisibleForTesting
    void validateToolCodeUnique(Long id, String code) {
        if (code == null) {
            return;
        }
        MesTmToolDO tool = toolMapper.selectByCode(code);
        if (tool == null) {
            return;
        }
        if (ObjUtil.notEqual(tool.getId(), id)) {
            throw exception(TM_TOOL_CODE_DUPLICATE);
        }
    }

    @Override
    public MesTmToolDO getTool(Long id) {
        return toolMapper.selectById(id);
    }

    @Override
    public PageResult<MesTmToolDO> getToolPage(MesTmToolPageReqVO pageReqVO) {
        return toolMapper.selectPage(pageReqVO);
    }

    @Override
    public Long getToolCountByToolTypeId(Long toolTypeId) {
        return toolMapper.selectCountByToolTypeId(toolTypeId);
    }

    @Override
    public List<MesTmToolDO> getToolList() {
        return toolMapper.selectList();
    }

    @Override
    public List<MesTmToolDO> getToolList(Collection<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return Collections.emptyList();
        }
        return toolMapper.selectByIds(ids);
    }

}
