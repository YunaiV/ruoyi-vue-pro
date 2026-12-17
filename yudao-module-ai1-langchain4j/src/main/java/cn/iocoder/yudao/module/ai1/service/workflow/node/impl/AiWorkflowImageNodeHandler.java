package cn.iocoder.yudao.module.ai1.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.util.validation.ValidationUtils;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.image.vo.AiImageDrawReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.creation.image.vo.midjourney.AiMidjourneyImagineReqVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.creation.image.AiImageDO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai1.enums.creation.image.AiImageModeEnum;
import cn.iocoder.yudao.module.ai1.enums.creation.image.AiImageStatusEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiModelTypeEnum;
import cn.iocoder.yudao.module.ai1.enums.model.AiPlatformEnum;
import cn.iocoder.yudao.module.ai1.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai1.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai1.service.creation.image.AiImageService;
import cn.iocoder.yudao.module.ai1.service.model.AiModelService;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowRunGraphValidator;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai1.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_EXECUTE_FAIL;
import static cn.iocoder.yudao.module.ai1.enums.ErrorCodeConstants.WORKFLOW_IMAGE_FAIL;
import static cn.iocoder.yudao.module.ai1.service.workflow.graph.AiWorkflowGraphParser.*;

/**
 * AI 工作流「生图」节点处理器：复用 AI 绘画（{@link AiImageService}）的提交、转存与记录，不另做供应商、参数与产物链路
 *
 * 1. 提交：按模型平台分流。Midjourney 走 {@link AiImageService#midjourneyImagine}（文生图、图生图、一致性），
 *    其它（通用模型、Seedream）走 {@link AiImageService#drawImage}；请求按画图页同一个 VO 校验，参数名与画图页表单一致
 * 2. 等待：在节点线程中每隔 yudao.ai1.workflow.image.poll-interval 查询一次 ai1_image，直到成功、失败或超时；超时、停止由执行器中断节点线程
 * 3. 产物：图片由绘画转存到文件服务，记录在 ai1_image（user_id 为运行的触发用户，没有时为 0），「我的绘画」可以看到
 * 4. 停止、超时：只中断本节点的等待，上游任务撤不回，可能仍会出图并计费，结果只留在 ai1_image，不写入节点输出；失败不重试
 * 5. 用量：与绘画一致，不写请求日志；Seedream 的用量在 ai1_image.seedream_options.usage
 *
 * 配置：modelId、prompt、negativePrompt、referenceImageUrls、crefUrl、srefUrl（以上可以包含引用），
 * 以及画图页的其它参数（width、height、sizeLevel、aspectRatio、quality、mode、version 等）、timeoutSeconds；
 * 输入快照：渲染后的请求参数；
 * 输出 {"imageId": 绘画记录编号, "url": 图片地址, "urls": [图片地址], "width": 宽, "height": 高}，MJ 为四宫格原图，不拆分
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowImageNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 输入快照中不包含的配置：只影响节点执行，不是生图参数
     */
    private static final List<String> NON_REQUEST_CONFIGS = Arrays.asList(CONFIG_TIMEOUT_SECONDS, CONFIG_MAX_RETRIES);

    @Resource
    private AiImageService imageService;
    @Resource
    private AiModelService modelService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private Validator validator;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.IMAGE;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        // 1. 画图页的参数原样带上
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        config.forEach((key, value) -> {
            if (!NON_REQUEST_CONFIGS.contains(key) && value != null) {
                inputs.put(key, value);
            }
        });
        // 2. 可以包含引用的参数：渲染；参考图取到数组时展开
        Map<String, Object> state = context.getState();
        inputs.put(CONFIG_PROMPT, AiWorkflowGraphParser.render(config.getString(CONFIG_PROMPT), state));
        inputs.put(CONFIG_NEGATIVE_PROMPT, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_NEGATIVE_PROMPT), state)));
        inputs.put(CONFIG_CREF_URL, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_CREF_URL), state)));
        inputs.put(CONFIG_SREF_URL, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_SREF_URL), state)));
        List<String> referenceImageUrls = new ArrayList<>();
        if (config.get(CONFIG_REFERENCE_IMAGE_URLS) instanceof JSONArray) {
            for (Object url : config.getJSONArray(CONFIG_REFERENCE_IMAGE_URLS)) {
                Object value = url instanceof String ? AiWorkflowGraphParser.evaluate((String) url, state) : null;
                if (value instanceof List) {
                    for (Object item : (List<?>) value) {
                        addUrl(referenceImageUrls, item);
                    }
                } else {
                    addUrl(referenceImageUrls, value);
                }
            }
        }
        inputs.put(CONFIG_REFERENCE_IMAGE_URLS, referenceImageUrls.isEmpty() ? null : referenceImageUrls);
        inputs.values().removeIf(ObjUtil::isNull);
        return inputs;
    }

    private static void addUrl(List<String> urls, Object value) {
        String url = StrUtil.trim(AiWorkflowGraphParser.formatValue(value));
        if (StrUtil.isNotEmpty(url)) {
            urls.add(url);
        }
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 校验模型：存在、已启用，并且是图片模型
        AiModelDO model = modelService.validateModel(((Number) inputs.get(CONFIG_MODEL_ID)).longValue());
        if (!AiModelTypeEnum.IMAGE.getType().equals(model.getType())) {
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "模型(" + model.getName() + ")不是图片模型");
        }
        // 2. 提交：与画图页同一个 VO、同一条链路；用户为运行的触发用户，没有时为 0
        Long userId = ObjUtil.defaultIfNull(context.getUserId(), 0L);
        Long imageId;
        if (AiPlatformEnum.MIDJOURNEY.getPlatform().equals(model.getPlatform())) {
            AiMidjourneyImagineReqVO reqVO = JSON.parseObject(JSON.toJSONString(inputs), AiMidjourneyImagineReqVO.class);
            reqVO.setMode(ObjUtil.defaultIfNull(reqVO.getMode(), AiImageModeEnum.MIDJOURNEY_IMAGINE.getMode()));
            validateRequest(reqVO);
            imageId = imageService.midjourneyImagine(userId, reqVO);
        } else {
            AiImageDrawReqVO reqVO = JSON.parseObject(JSON.toJSONString(inputs), AiImageDrawReqVO.class);
            validateRequest(reqVO);
            imageId = imageService.drawImage(userId, reqVO);
        }
        // 已提交即可能计费：记录运行、节点与绘画记录的对应，超时、停止后节点没有输出时据此追查
        log.info("[execute][运行({}) 节点({}) 已提交生图，绘画记录({})]", context.getRunId(), context.getNode().getId(), imageId);
        // 3. 等待结果：成功、失败时返回；超时、停止时节点线程被中断
        AiImageDO image = waitImage(imageId);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_IMAGE_ID, image.getId());
        outputs.put(OUTPUT_URL, image.getPicUrl());
        outputs.put(OUTPUT_URLS, CollUtil.newArrayList(image.getPicUrl()));
        outputs.put(OUTPUT_WIDTH, image.getWidth());
        outputs.put(OUTPUT_HEIGHT, image.getHeight());
        return AiWorkflowNodeResult.of(outputs);
    }

    /**
     * 按 VO 上的校验注解校验请求，不通过时节点失败（业务异常，不重试）
     */
    private void validateRequest(Object reqVO) {
        try {
            ValidationUtils.validate(validator, reqVO);
        } catch (ConstraintViolationException ex) {
            String message = ex.getConstraintViolations().stream().map(ConstraintViolation::getMessage)
                    .sorted().collect(Collectors.joining("；"));
            throw exception0(WORKFLOW_EXECUTE_FAIL.getCode(), "生图参数不正确：" + message);
        }
    }

    /**
     * 等待生图结果：每隔 yudao.ai1.workflow.image.poll-interval 查询一次
     *
     * @param imageId 绘画记录编号
     * @return 成功的绘画记录
     * @throws IllegalStateException 等待中被中断（超时、停止）
     */
    private AiImageDO waitImage(Long imageId) {
        long pollIntervalMillis = aiProperties.getWorkflow().getImage().getPollInterval().toMillis();
        while (true) {
            try {
                Thread.sleep(pollIntervalMillis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("等待生图结果时被中断，绘画记录(" + imageId + ")可能稍后完成");
            }
            AiImageDO image = imageService.getImage(imageId);
            if (image == null) {
                throw exception(WORKFLOW_IMAGE_FAIL, "绘画记录(" + imageId + ")不存在");
            }
            if (AiImageStatusEnum.SUCCESS.getStatus().equals(image.getStatus())) {
                return image;
            }
            if (AiImageStatusEnum.FAIL.getStatus().equals(image.getStatus())) {
                throw exception(WORKFLOW_IMAGE_FAIL, StrUtil.blankToDefault(image.getErrorMessage(), "未知原因"));
            }
        }
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        int timeoutSeconds = ObjUtil.defaultIfNull(node.getConfig().getInteger(CONFIG_TIMEOUT_SECONDS),
                aiProperties.getWorkflow().getImage().getTimeoutSeconds());
        return Math.max(1, Math.min(timeoutSeconds, AiWorkflowRunGraphValidator.IMAGE_MAX_TIMEOUT_SECONDS));
    }

    /**
     * 不重试：每次提交都会计费
     */
    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return 0;
    }

}
