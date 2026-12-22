package cn.iocoder.yudao.module.iot.controller.admin.rule;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.sink.IotDataSinkPageReqVO;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.sink.IotDataSinkRespVO;
import cn.iocoder.yudao.module.iot.controller.admin.rule.vo.data.sink.IotDataSinkSaveReqVO;
import cn.iocoder.yudao.module.iot.dal.dataobject.rule.IotDataSinkDO;
import cn.iocoder.yudao.module.iot.service.rule.data.IotDataSinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;

@Tag(name = "管理后台 - IoT 数据流转目的")
@RestController
@RequestMapping("/iot/data-sink")
@Validated
public class IotDataSinkController {

    @Resource
    private IotDataSinkService dataSinkService;

    @PostMapping("/create")
    @Operation(summary = "新增数据目的")
    @PreAuthorize("@ss.hasPermission('iot:data-sink:create')")
    public CommonResult<Long> createDataSink(@Valid @RequestBody IotDataSinkSaveReqVO createReqVO) {
        return success(dataSinkService.createDataSink(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新数据目的")
    @PreAuthorize("@ss.hasPermission('iot:data-sink:update')")
    public CommonResult<Boolean> updateDataSink(@Valid @RequestBody IotDataSinkSaveReqVO updateReqVO) {
        dataSinkService.updateDataSink(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除数据目的")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('iot:data-sink:delete')")
    public CommonResult<Boolean> deleteDataSink(@RequestParam("id") Long id) {
        dataSinkService.deleteDataSink(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询数据目的")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('iot:data-sink:query')")
    public CommonResult<IotDataSinkRespVO> getDataSink(@RequestParam("id") Long id) {
        IotDataSinkDO sink = dataSinkService.getDataSink(id);
        return success(BeanUtils.toBean(sink, IotDataSinkRespVO.class));
    }

    @GetMapping("/page")
    @Operation(summary = "查询数据目的分页")
    @PreAuthorize("@ss.hasPermission('iot:data-sink:query')")
    public CommonResult<PageResult<IotDataSinkRespVO>> getDataSinkPage(@Valid IotDataSinkPageReqVO pageReqVO) {
        PageResult<IotDataSinkDO> pageResult = dataSinkService.getDataSinkPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, IotDataSinkRespVO.class));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询数据目的精简列表", description = "主要用于前端的下拉选项")
    public CommonResult<List<IotDataSinkRespVO>> getSimpleDataSinkList() {
        List<IotDataSinkDO> list = dataSinkService.getDataSinkListByStatus(CommonStatusEnum.ENABLE.getStatus());
        return success(convertList(list, sink -> // 只返回 id、name 字段
                new IotDataSinkRespVO().setId(sink.getId()).setName(sink.getName())));
    }

}
