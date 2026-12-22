package cn.iocoder.yudao.module.ai.controller.admin.creation.image;

import cn.hutool.core.util.ObjUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.framework.ratelimiter.core.annotation.RateLimiter;
import cn.iocoder.yudao.framework.ratelimiter.core.keyresolver.impl.UserRateLimiterKeyResolver;
import cn.iocoder.yudao.framework.tenant.core.aop.TenantIgnore;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.AiImageDrawReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.AiImageOptimizePromptReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.AiImagePageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.AiImagePublicPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.AiImageRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.AiImageUpdateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.midjourney.AiMidjourneyActionReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.midjourney.AiMidjourneyBlendReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.midjourney.AiMidjourneyImagineReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.midjourney.AiMidjourneyModalReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.image.vo.midjourney.AiMidjourneySwapFaceReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai.enums.creation.image.AiImageInputRoleEnum;
import cn.iocoder.yudao.module.ai.framework.ai.core.model.midjourney.api.MidjourneyApi;
import cn.iocoder.yudao.module.ai.service.creation.image.AiImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import jakarta.annotation.security.PermitAll;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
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
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Tag(name = "管理后台 - AI 图片生成")
@RestController
@RequestMapping("/ai/image")
@Validated
@Slf4j
public class AiImageController {

    @Resource
    private AiImageService imageService;

    @GetMapping("/my-page")
    @Operation(summary = "查询【我的】绘图分页")
    public CommonResult<PageResult<AiImageRespVO>> getImagePageMy(@Validated PageParam pageReqVO) {
        PageResult<AiImageDO> pageResult = imageService.getImageMyPage(getLoginUserId(), pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiImageRespVO.class, AiImageController::clearMyResp));
    }

    @GetMapping("/market-page")
    @Operation(summary = "查询图片市场分页")
    public CommonResult<PageResult<AiImageRespVO>> getImageMarketPage(@Validated AiImagePublicPageReqVO pageReqVO) {
        PageResult<AiImageDO> pageResult = imageService.getImagePublicPage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiImageRespVO.class, AiImageController::clearPublicResp));
    }

    @GetMapping("/market-detail")
    @Operation(summary = "查询图片市场详情")
    @Parameter(name = "id", required = true, description = "绘画编号", example = "1024")
    public CommonResult<AiImageRespVO> getImageMarketDetail(@RequestParam("id") Long id) {
        AiImageDO image = imageService.getImagePublic(id);
        return success(BeanUtils.toBean(image, AiImageRespVO.class, AiImageController::clearPublicResp));
    }

    /**
     * 清空公开作品不对外展示的字段；蒙版等过程图片，也不对外展示
     */
    private static void clearPublicResp(AiImageRespVO respVO) {
        respVO.setUserId(null).setProviderId(null).setTaskId(null).setErrorMessage(null)
                .setInputImages(filterList(respVO.getInputImages(),
                        item -> ObjUtil.notEqual(item.getRole(), AiImageInputRoleEnum.MASK.getRole())));
    }

    @GetMapping("/get-my")
    @Operation(summary = "查询【我的】绘图记录", description = "包含按钮动作、局部重绘产生的子任务")
    @Parameter(name = "id", required = true, description = "绘画编号", example = "1024")
    public CommonResult<AiImageRespVO> getImageMy(@RequestParam("id") Long id) {
        AiImageDO image = imageService.getImage(id);
        if (image == null || ObjUtil.notEqual(getLoginUserId(), image.getUserId())) {
            return success(null);
        }
        AiImageRespVO respVO = buildImageDetail(image);
        clearMyResp(respVO);
        return success(respVO);
    }

    /**
     * 清空【我的】作品不展示的字段：公开状态只由管理员在管理页维护，个人端不展示
     */
    private static void clearMyResp(AiImageRespVO respVO) {
        respVO.setPublicStatus(null);
        if (respVO.getChildren() != null) {
            respVO.getChildren().forEach(AiImageController::clearMyResp);
        }
    }

    @GetMapping("/my-list-by-ids")
    @Operation(summary = "按编号查询【我的】绘图记录列表")
    @Parameter(name = "ids", required = true, description = "绘画编号数组", example = "1024,2048")
    public CommonResult<List<AiImageRespVO>> getImageListMyByIds(@RequestParam("ids") List<Long> ids) {
        List<AiImageDO> imageList = imageService.getImageList(ids);
        imageList.removeIf(item -> ObjUtil.notEqual(getLoginUserId(), item.getUserId()));
        return success(BeanUtils.toBean(imageList, AiImageRespVO.class, AiImageController::clearMyResp));
    }

    @Operation(summary = "生成图片")
    @PostMapping("/draw")
    public CommonResult<Long> drawImage(@Valid @RequestBody AiImageDrawReqVO drawReqVO) {
        return success(imageService.drawImage(getLoginUserId(), drawReqVO));
    }

    @Operation(summary = "生成专业绘画指令", description = "使用默认的对话模型，把描述改写为专业的绘画提示词")
    @PostMapping("/optimize-prompt")
    @RateLimiter(time = 60, count = 10, keyResolver = UserRateLimiterKeyResolver.class)
    public CommonResult<String> optimizePrompt(@Valid @RequestBody AiImageOptimizePromptReqVO reqVO) {
        return success(imageService.optimizePrompt(getLoginUserId(), reqVO));
    }

    @Operation(summary = "删除【我的】绘画记录")
    @DeleteMapping("/delete-my")
    @Parameter(name = "id", required = true, description = "绘画编号", example = "1024")
    public CommonResult<Boolean> deleteImageMy(@RequestParam("id") Long id) {
        imageService.deleteImageMy(id, getLoginUserId());
        return success(true);
    }

    // ================ midjourney 专属 ================

    @Operation(summary = "【Midjourney】生成图片", description = "文生图、图生图、一致性")
    @PostMapping("/midjourney/imagine")
    public CommonResult<Long> midjourneyImagine(@Valid @RequestBody AiMidjourneyImagineReqVO reqVO) {
        return success(imageService.midjourneyImagine(getLoginUserId(), reqVO));
    }

    @Operation(summary = "【Midjourney】融图")
    @PostMapping("/midjourney/blend")
    public CommonResult<Long> midjourneyBlend(@Valid @RequestBody AiMidjourneyBlendReqVO reqVO) {
        return success(imageService.midjourneyBlend(getLoginUserId(), reqVO));
    }

    @Operation(summary = "【Midjourney】换脸")
    @PostMapping("/midjourney/swap-face")
    public CommonResult<Long> midjourneySwapFace(@Valid @RequestBody AiMidjourneySwapFaceReqVO reqVO) {
        return success(imageService.midjourneySwapFace(getLoginUserId(), reqVO));
    }

    @Operation(summary = "【Midjourney】通知图片进展", description = "由 Midjourney Proxy 回调")
    @PostMapping("/midjourney/notify") // 必须是 POST 方法，否则会报错
    @PermitAll
    @TenantIgnore
    public CommonResult<Boolean> midjourneyNotify(@Valid @RequestBody MidjourneyApi.Notify notify) {
        imageService.midjourneyNotify(notify);
        return success(true);
    }

    @Operation(summary = "【Midjourney】Action 操作（二次生成图片）", description = "例如说：放大、缩小、U1、U2 等")
    @PostMapping("/midjourney/action")
    public CommonResult<Long> midjourneyAction(@Valid @RequestBody AiMidjourneyActionReqVO reqVO) {
        return success(imageService.midjourneyAction(getLoginUserId(), reqVO));
    }

    @Operation(summary = "【Midjourney】局部重绘", description = "提交蒙版：黑色背景，白色为重绘区域")
    @PostMapping("/midjourney/modal")
    public CommonResult<Long> midjourneyModal(@Valid @RequestBody AiMidjourneyModalReqVO reqVO) {
        return success(imageService.midjourneyModal(getLoginUserId(), reqVO));
    }

    // ================ 图片生成管理 ================

    @GetMapping("/page")
    @Operation(summary = "查询绘画分页")
    @PreAuthorize("@ss.hasPermission('ai:image:query')")
    public CommonResult<PageResult<AiImageRespVO>> getImagePage(@Validated AiImagePageReqVO pageReqVO) {
        PageResult<AiImageDO> pageResult = imageService.getImagePage(pageReqVO);
        return success(BeanUtils.toBean(pageResult, AiImageRespVO.class));
    }

    @GetMapping("/get")
    @Operation(summary = "查询绘画", description = "任务详情：包含按钮动作、局部重绘产生的子任务")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:image:query')")
    public CommonResult<AiImageRespVO> getImage(@RequestParam("id") Long id) {
        AiImageDO image = imageService.getImage(id);
        if (image == null) {
            return success(null);
        }
        return success(buildImageDetail(image));
    }

    private AiImageRespVO buildImageDetail(AiImageDO image) {
        List<AiImageDO> children = imageService.getImageListByParentId(image.getId());
        return BeanUtils.toBean(image, AiImageRespVO.class)
                .setChildren(BeanUtils.toBean(children, AiImageRespVO.class));
    }

    @PutMapping("/update")
    @Operation(summary = "更新绘画")
    @PreAuthorize("@ss.hasPermission('ai:image:update')")
    public CommonResult<Boolean> updateImage(@Valid @RequestBody AiImageUpdateReqVO updateReqVO) {
        imageService.updateImage(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除绘画")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:image:delete')")
    public CommonResult<Boolean> deleteImage(@RequestParam("id") Long id) {
        imageService.deleteImage(id);
        return success(true);
    }

}
