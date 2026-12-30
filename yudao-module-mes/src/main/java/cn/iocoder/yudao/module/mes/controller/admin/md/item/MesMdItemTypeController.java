package cn.iocoder.yudao.module.mes.controller.admin.md.item;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.common.validation.InEnum;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.type.MesMdItemTypeListReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.type.MesMdItemTypeRespVO;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.type.MesMdItemTypeSaveReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesMdItemTypeDO;
import cn.iocoder.yudao.module.mes.service.md.item.MesMdItemTypeService;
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

@Tag(name = "管理后台 - MES 物料产品分类")
@RestController
@RequestMapping("/mes/md/item-type")
@Validated
public class MesMdItemTypeController {

    @Resource
    private MesMdItemTypeService itemTypeService;

    @PostMapping("/create")
    @Operation(summary = "新增物料产品分类")
    @PreAuthorize("@ss.hasPermission('mes:md-item-type:create')")
    public CommonResult<Long> createItemType(@Valid @RequestBody MesMdItemTypeSaveReqVO createReqVO) {
        return success(itemTypeService.createItemType(createReqVO));
    }

    @PutMapping("/update")
    @Operation(summary = "更新物料产品分类")
    @PreAuthorize("@ss.hasPermission('mes:md-item-type:update')")
    public CommonResult<Boolean> updateItemType(@Valid @RequestBody MesMdItemTypeSaveReqVO updateReqVO) {
        itemTypeService.updateItemType(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除物料产品分类")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('mes:md-item-type:delete')")
    public CommonResult<Boolean> deleteItemType(@RequestParam("id") Long id) {
        itemTypeService.deleteItemType(id);
        return success(true);
    }

    @GetMapping("/get")
    @Operation(summary = "查询物料产品分类")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('mes:md-item-type:query')")
    public CommonResult<MesMdItemTypeRespVO> getItemType(@RequestParam("id") Long id) {
        MesMdItemTypeDO itemType = itemTypeService.getItemType(id);
        return success(BeanUtils.toBean(itemType, MesMdItemTypeRespVO.class));
    }

    @GetMapping("/list")
    @Operation(summary = "查询物料产品分类列表")
    @PreAuthorize("@ss.hasPermission('mes:md-item-type:query')")
    public CommonResult<List<MesMdItemTypeRespVO>> getItemTypeList(@Valid MesMdItemTypeListReqVO listReqVO) {
        List<MesMdItemTypeDO> list = itemTypeService.getItemTypeList(listReqVO);
        return success(BeanUtils.toBean(list, MesMdItemTypeRespVO.class));
    }

    @GetMapping("/simple-list")
    @Operation(summary = "查询物料产品分类精简列表", description = "默认包含启用和停用的分类，可按状态筛选，主要用于前端的下拉选项")
    @Parameter(name = "status", description = "状态，参见 CommonStatusEnum 枚举", example = "0")
    public CommonResult<List<MesMdItemTypeRespVO>> getSimpleItemTypeList(
            @RequestParam(value = "status", required = false) @InEnum(CommonStatusEnum.class) Integer status) {
        List<MesMdItemTypeDO> list = itemTypeService.getItemTypeList(
                new MesMdItemTypeListReqVO().setStatus(status));
        return success(convertList(list, itemType -> new MesMdItemTypeRespVO()
                .setId(itemType.getId()).setName(itemType.getName()).setParentId(itemType.getParentId())
                .setCode(itemType.getCode()).setRemark(itemType.getRemark())
                .setItemOrProduct(itemType.getItemOrProduct()).setStatus(itemType.getStatus())));
    }

}
