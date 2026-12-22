package cn.iocoder.yudao.module.ai.controller.admin.creation.speech;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.framework.common.util.object.BeanUtils;
import cn.iocoder.yudao.module.ai.controller.admin.creation.speech.vo.AiSpeechGenerateReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.speech.vo.AiSpeechPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.creation.speech.vo.AiSpeechRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.speech.AiSpeechDO;
import cn.iocoder.yudao.module.ai.service.creation.speech.AiSpeechService;
import cn.iocoder.yudao.module.infra.api.file.FileApi;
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
@Tag(name = "管理后台 - AI 语音生成")
@RestController
@RequestMapping("/ai/speech")
@Validated
public class AiSpeechController {

    @Resource
    private AiSpeechService speechService;

    @Resource
    private FileApi fileApi;
    @Resource
    private AdminUserApi adminUserApi;

    @PostMapping("/generate")
    @Operation(summary = "合成语音")
    public CommonResult<Long> generateSpeech(@Valid @RequestBody AiSpeechGenerateReqVO reqVO) {
        return success(speechService.generateSpeech(getLoginUserId(), reqVO));
    }

    @GetMapping("/my-page")
    @Operation(summary = "获得【我的】语音分页")
    public CommonResult<PageResult<AiSpeechRespVO>> getSpeechMyPage(@Validated PageParam pageReqVO) {
        PageResult<AiSpeechDO> pageResult = speechService.getSpeechMyPage(getLoginUserId(), pageReqVO);
        return success(new PageResult<>(convertList(pageResult.getList(), this::buildSpeech), pageResult.getTotal()));
    }

    @GetMapping("/get-my")
    @Operation(summary = "获得【我的】语音")
    @Parameter(name = "id", required = true, description = "编号", example = "1024")
    public CommonResult<AiSpeechRespVO> getSpeechMy(@RequestParam("id") Long id) {
        AiSpeechDO speech = speechService.getSpeechMy(id, getLoginUserId());
        return success(buildSpeech(speech));
    }

    @DeleteMapping("/delete-my")
    @Operation(summary = "删除【我的】语音")
    @Parameter(name = "id", required = true, description = "编号", example = "1024")
    public CommonResult<Boolean> deleteSpeechMy(@RequestParam("id") Long id) {
        speechService.deleteSpeechMy(id, getLoginUserId());
        return success(true);
    }

    // ================ 语音生成管理 ================

    @GetMapping("/page")
    @Operation(summary = "获得语音分页")
    @PreAuthorize("@ss.hasPermission('ai:speech:query')")
    public CommonResult<PageResult<AiSpeechRespVO>> getSpeechPage(@Validated AiSpeechPageReqVO pageReqVO) {
        PageResult<AiSpeechDO> pageResult = speechService.getSpeechPage(pageReqVO);
        return success(new PageResult<>(buildSpeechList(pageResult.getList()), pageResult.getTotal()));
    }

    @GetMapping("/get")
    @Operation(summary = "获得语音")
    @Parameter(name = "id", description = "编号", required = true, example = "1024")
    @PreAuthorize("@ss.hasPermission('ai:speech:query')")
    public CommonResult<AiSpeechRespVO> getSpeech(@RequestParam("id") Long id) {
        AiSpeechDO speech = speechService.getSpeech(id);
        if (speech == null) {
            return success(null);
        }
        return success(buildSpeechList(Collections.singletonList(speech)).get(0));
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除语音")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('ai:speech:delete')")
    public CommonResult<Boolean> deleteSpeech(@RequestParam("id") Long id) {
        speechService.deleteSpeech(id);
        return success(true);
    }

    // ========== VO 拼装 ==========

    /**
     * 构建语音列表：管理端拼接用户昵称
     */
    private List<AiSpeechRespVO> buildSpeechList(List<AiSpeechDO> list) {
        Map<Long, AdminUserRespDTO> userMap = adminUserApi.getUserMap(convertSet(list, AiSpeechDO::getUserId));
        return convertList(list, speech -> {
            AiSpeechRespVO respVO = buildSpeech(speech);
            MapUtils.findAndThen(userMap, speech.getUserId(), user -> respVO.setUserNickname(user.getNickname()));
            return respVO;
        });
    }

    /**
     * 构建语音：不返回密钥编号、任务编号
     */
    private AiSpeechRespVO buildSpeech(AiSpeechDO speech) {
        // 生成中、失败的语音没有音频地址，presignGetUrlQuietly 不处理空地址，所以先判断
        return BeanUtils.toBean(speech, AiSpeechRespVO.class, respVO -> respVO.setAudioUrl(
                StrUtil.isNotEmpty(speech.getAudioUrl()) ? fileApi.presignGetUrlQuietly(speech.getAudioUrl()) : null));
    }

}
