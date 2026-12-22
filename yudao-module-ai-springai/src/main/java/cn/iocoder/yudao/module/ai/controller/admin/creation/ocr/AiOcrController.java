package cn.iocoder.yudao.module.ai.controller.admin.creation.ocr;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.model.vo.model.AiModelRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.ocr.vo.AiOcrPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.ocr.vo.AiOcrRecognizeReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.ocr.vo.AiOcrRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.ocr.AiOcrDO;
import cn.iocoder.yudao.module.ai.service.model.AiModelService;
import cn.iocoder.yudao.module.ai.service.creation.ocr.AiOcrService;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * @author 芋道源码
 */
@Tag(name = "管理后台 - OCR 文字识别")
@RestController
@RequestMapping("/ai/ocr")
@Validated
public class AiOcrController {

    @Resource
    private AiOcrService ocrService;

    @Resource
    private AiModelService modelService;
    @Resource
    private AdminUserApi adminUserApi;

    @GetMapping("/model-list")
    @Operation(summary = "查询可用的文字识别模型列表", description = "模型、API 密钥均启用，且平台支持文字识别；不返回密钥")
    public CommonResult<List<AiModelRespVO>> getOcrModelList() {
        return success(convertList(modelService.getOcrModelList(), model -> new AiModelRespVO()
                .setId(model.getId()).setName(model.getName()).setModel(model.getModel())
                .setPlatform(model.getPlatform()).setDescription(model.getDescription())
                .setIconUrl(model.getIconUrl())));
    }

    @PostMapping("/recognize")
    @Operation(summary = "识别图片中的文字", description = "图片先上传到文件服务；同步识别，成功、失败都会新增一条记录")
    public CommonResult<AiOcrRespVO> recognizeOcr(@Valid @RequestBody AiOcrRecognizeReqVO reqVO) {
        AiOcrDO ocr = ocrService.recognizeOcr(getLoginUserId(), reqVO);
        return success(BeanUtils.toBean(ocr, AiOcrRespVO.class));
    }

    @GetMapping("/my-page")
    @Operation(summary = "查询【我的】识别记录分页")
    public CommonResult<PageResult<AiOcrRespVO>> getOcrMyPage(@Validated PageParam pageReqVO) {
        PageResult<AiOcrDO> pageResult = ocrService.getOcrMyPage(getLoginUserId(), pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiOcrRespVO.class));
    }

    @GetMapping("/get-my")
    @Operation(summary = "查询【我的】识别记录")
    @Parameter(name = "id", required = true, description = "编号", example = "1024")
    public CommonResult<AiOcrRespVO> getOcrMy(@RequestParam("id") Long id) {
        AiOcrDO ocr = ocrService.getOcrMy(id, getLoginUserId());
        return success(BeanUtils.toBean(ocr, AiOcrRespVO.class));
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】识别记录")
    @Parameter(name = "id", required = true, description = "编号", example = "1024")
    public CommonResult<Boolean> deleteOcrMy(@RequestParam("id") Long id) {
        ocrService.deleteOcrMy(id, getLoginUserId());
        return success(true);
    }

    // ================ 图片识别管理 ================

    @GetMapping("/page")
    @Operation(summary = "查询识别记录分页")
    @PreAuthorize("@ss.hasPermission('ai:ocr:query')")
    public CommonResult<PageResult<AiOcrRespVO>> getOcrPage(@Validated AiOcrPageReqVO pageReqVO) {
        PageResult<AiOcrDO> pageResult = ocrService.getOcrPage(pageReqVO);
        return success(new PageResult<>(buildOcrList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "查询识别记录")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:ocr:query')")
    public CommonResult<AiOcrRespVO> getOcr(@RequestParam("id") Long id) {
        AiOcrDO ocr = ocrService.getOcr(id);
        if (ocr == null) {
            return success(null);
        }
        return success(buildOcrList(Collections.singletonList(ocr)).get(0));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除识别记录")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:ocr:delete')")
    public CommonResult<Boolean> deleteOcr(@RequestParam("id") Long id) {
        ocrService.deleteOcr(id);
        return success(true);
    }

    /**
     * 构建识别记录列表：管理端拼接用户昵称
     */
    private List<AiOcrRespVO> buildOcrList(List<AiOcrDO> list) {
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiOcrDO::getUserId));
        return BeanUtils.toBean(list, AiOcrRespVO.class, ocr ->
                MapUtils.findAndThen(userMap, ocr.getUserId(), user -> ocr.setUserNickname(user.getNickname())));
    }

}
