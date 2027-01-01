package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.controller.admin.creation.video.vo.AiVideoGenerateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.video.AiVideoDO;
import cn.iocoder.yudao.module.ai.enums.creation.video.AiVideoStatusEnum;
import cn.iocoder.yudao.module.ai.enums.creation.video.AiVideoTypeEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.creation.video.AiVideoService;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_CREATION_FAIL;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.*;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.VIDEO_DEFAULT_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.VIDEO_MAX_TIMEOUT_SECONDS;

/**
 * AI 工作流「生成视频」节点处理器：复用 AI 视频（{@link AiVideoService}）的模型校验、提交、同步、转存与记录，不另做供应商链路
 *
 * 1. 提交：与视频页同一个 VO、同一条链路（{@link AiVideoService#generateVideo}），请求在本地按模型校验通过后才插入记录、提交一次；
 *    提交结果未知时视频服务直接置为已失败，不重新提交
 * 2. 等待：在节点线程中每隔 yudao.ai.workflow.video.poll-interval 查询一次 ai_video，直到已完成、已失败或节点超时；
 *    查询服务商、转存、60 分钟超时都由视频的同步任务（AiVideoSyncJob）完成，节点不另外查询服务商，避免与同步任务重复转存。
 *    因此需要开启该同步任务，否则节点只能等到超时
 * 3. 产物：视频由同步任务转存到文件服务，记录在 ai_video（user_id 为运行的触发用户，没有时为 0），「我的视频」可以看到
 * 4. 停止、超时：只中断本节点的等待，服务商任务撤不回，可能仍会完成并计费，结果只留在 ai_video，不写入节点输出；失败不重试
 *
 * 配置：modelId、type（默认视频生成）、mode、prompt（可以包含引用）、resolution、ratio、duration、options、
 * inputUrls（角色 → 地址列表，每项可以包含引用，取到数组时展开）、timeoutSeconds；
 * 输出 {"videoId": 视频记录编号, "url": 视频地址, "duration": 时长（秒）}
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowVideoNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 节点名称，用于错误信息
     */
    private static final String NAME = "视频生成";

    /**
     * 输入快照中不包含的配置：只影响节点执行，不是视频参数
     */
    private static final List<String> NON_REQUEST_CONFIGS = Arrays.asList(CONFIG_TIMEOUT_SECONDS, CONFIG_MAX_RETRIES);

    @Resource
    private AiVideoService videoService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private Validator validator;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.VIDEO;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        // 1. 视频页的参数原样带上
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> inputs = new LinkedHashMap<>();
        config.forEach((key, value) -> {
            if (!NON_REQUEST_CONFIGS.contains(key) && value != null) {
                inputs.put(key, value);
            }
        });
        // 2. 可以包含引用的参数：渲染；输入文件按角色渲染，取到数组时展开，没有地址的角色去掉
        Map<String, Object> state = context.getState();
        inputs.put(CONFIG_TYPE, ObjUtil.defaultIfNull(config.getInteger(CONFIG_TYPE), AiVideoTypeEnum.GENERATE.getType()));
        inputs.put(CONFIG_PROMPT, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_PROMPT), state)));
        Map<String, List<String>> inputUrls = new LinkedHashMap<>();
        JSONObject roles = config.getJSONObject(CONFIG_INPUT_URLS);
        if (roles != null) {
            roles.forEach((role, value) -> {
                List<String> urls = new ArrayList<>();
                AiWorkflowCreationNodeUtils.renderUrls(value, state, urls);
                if (!urls.isEmpty()) {
                    inputUrls.put(role, urls);
                }
            });
        }
        inputs.put(CONFIG_INPUT_URLS, inputUrls.isEmpty() ? null : inputUrls);
        inputs.values().removeIf(ObjUtil::isNull);
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1.1 校验请求：与视频页同一个 VO；输入文件只接受 http(s)
        AiVideoGenerateReqVO reqVO = JSON.parseObject(JSON.toJSONString(inputs), AiVideoGenerateReqVO.class);
        AiWorkflowCreationNodeUtils.validateRequest(validator, reqVO, NAME);
        if (reqVO.getInputUrls() != null) {
            for (List<String> urls : reqVO.getInputUrls().values()) {
                // 输入快照来自 buildInputs，没有地址的角色已去掉；JSON 解析出 null 的角色同样视为没有地址
                if (urls == null) {
                    continue;
                }
                for (String url : urls) {
                    AiWorkflowCreationNodeUtils.validateHttpUrl(url, "输入文件地址", NAME);
                }
            }
        }
        // 1.2 提交：模型、创作类型、参数由视频服务校验，不通过时不插入记录
        Long videoId = videoService.generateVideo(AiWorkflowCreationNodeUtils.getUserId(context), reqVO);
        // 已提交即可能计费：记录运行、节点与视频记录的对应，超时、停止后节点没有输出时据此追查
        log.info("[execute][运行({}) 节点({}) 已提交视频生成，视频记录({})]", context.getRunId(), context.getNode().getId(), videoId);

        // 2. 等待结果：已完成、已失败时返回；超时、停止时节点线程被中断
        AiVideoDO video = waitVideo(videoId);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_VIDEO_ID, video.getId());
        outputs.put(OUTPUT_URL, video.getVideoUrl());
        outputs.put(OUTPUT_DURATION, video.getDuration());
        return AiWorkflowNodeResult.of(outputs);
    }

    /**
     * 等待视频结果：每隔一个查询间隔查询一次 ai_video；查询服务商、转存由视频的同步任务完成
     *
     * @param videoId 视频记录编号
     * @return 已完成的视频记录
     */
    private AiVideoDO waitVideo(Long videoId) {
        Duration pollInterval = aiProperties.getWorkflow().getVideo().getPollInterval();
        while (true) {
            // 提交失败时记录已是已失败：先查询一次，不用等一个间隔
            AiVideoDO video = videoService.getVideo(videoId);
            if (video == null) {
                throw exception(WORKFLOW_CREATION_FAIL, NAME, "视频记录(" + videoId + ")不存在");
            }
            if (AiVideoStatusEnum.SUCCESS.getStatus().equals(video.getStatus())) {
                return video;
            }
            if (AiVideoStatusEnum.FAIL.getStatus().equals(video.getStatus())) {
                throw exception(WORKFLOW_CREATION_FAIL, NAME, StrUtil.blankToDefault(video.getErrorMessage(), "未知原因")
                        + "（视频记录 " + videoId + "）");
            }
            AiWorkflowCreationNodeUtils.sleep(pollInterval, "等待视频生成结果时被中断，视频记录(" + videoId + ")可能稍后完成");
        }
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        return AiWorkflowCreationNodeUtils.getTimeoutSeconds(node, VIDEO_DEFAULT_TIMEOUT_SECONDS, VIDEO_MAX_TIMEOUT_SECONDS);
    }

    /**
     * 不重试：每次提交都会计费
     */
    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return 0;
    }

}
