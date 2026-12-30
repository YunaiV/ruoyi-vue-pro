package cn.iocoder.yudao.module.ai.service.workflow.node.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.module.ai.controller.admin.creation.music.vo.AiMusicGenerateReqVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.creation.music.AiMusicDO;
import cn.iocoder.yudao.module.ai.enums.creation.music.AiMusicStatusEnum;
import cn.iocoder.yudao.module.ai.enums.workflow.AiWorkflowNodeTypeEnum;
import cn.iocoder.yudao.module.ai.framework.ai.config.YudaoAiProperties;
import cn.iocoder.yudao.module.ai.service.creation.music.AiMusicService;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser;
import cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraph;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeContext;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeHandler;
import cn.iocoder.yudao.module.ai.service.workflow.node.AiWorkflowNodeResult;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import jakarta.validation.Validator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.module.ai.enums.ErrorCodeConstants.WORKFLOW_CREATION_FAIL;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowGraphParser.*;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.MUSIC_DEFAULT_TIMEOUT_SECONDS;
import static cn.iocoder.yudao.module.ai.service.workflow.graph.AiWorkflowRunGraphValidator.MUSIC_MAX_TIMEOUT_SECONDS;

/**
 * AI 工作流「生成音乐」节点处理器：复用 AI 音乐（{@link AiMusicService#generateMusic}）的模型校验、提交、同步、拆分、转存与记录
 *
 * 1. 提交：与音乐页同一个 VO（灵感模式、自定义模式），插入占位行后提交中转一次；提交失败时音乐服务直接置为已失败，不重新提交
 * 2. 等待：在节点线程中每隔 yudao.ai.workflow.music.poll-interval 查询一次 ai_music：
 *    2.1 占位行未拆分（待处理、生成中）时继续等待；未拆分就已失败、或未拆分却是其它状态的，节点失败
 *    2.2 拆分后同一任务有多首（共享 provider_id、task_id），全部结束（已完成、已失败）后返回已完成且有音频地址的各首；
 *        没有可用的、或查不到拆分出的歌曲时节点失败
 *    查询中转、拆分、转存、30 分钟超时都由音乐的同步任务（AiMusicSyncJob）完成，节点不另外查询中转。因此需要开启该同步任务，否则节点只能等到超时
 * 3. 产物：记录在 ai_music（user_id 为运行的触发用户，没有时为 0），「我的音乐」可以看到
 * 4. 停止、超时：只中断本节点的等待，中转任务撤不回，可能仍会完成并计费，结果只留在 ai_music，不写入节点输出；失败不重试
 *
 * 配置：modelId、generateMode、prompt、lyric、tags、title（以上文本可以包含引用）、makeInstrumental、timeoutSeconds；
 * 输出 {"musicId": 第一首的记录编号, "musicIds": [各首的记录编号], "url": 第一首的音频地址, "urls": [各首的音频地址],
 * "title": 第一首的名称, "coverUrl": 第一首的封面地址, "duration": 第一首的时长（秒）}
 *
 * @author 芋道源码
 */
@Component
@Slf4j
public class AiWorkflowMusicNodeHandler implements AiWorkflowNodeHandler {

    /**
     * 节点名称，用于错误信息
     */
    private static final String NAME = "音乐生成";

    @Resource
    private AiMusicService musicService;

    @Resource
    private YudaoAiProperties aiProperties;

    @Resource
    private Validator validator;

    @Override
    public AiWorkflowNodeTypeEnum getType() {
        return AiWorkflowNodeTypeEnum.MUSIC;
    }

    @Override
    public Map<String, Object> buildInputs(AiWorkflowNodeContext context) {
        JSONObject config = context.getNode().getConfig();
        Map<String, Object> state = context.getState();
        Map<String, Object> inputs = new LinkedHashMap<>();
        inputs.put(CONFIG_MODEL_ID, config.getLong(CONFIG_MODEL_ID));
        inputs.put(CONFIG_GENERATE_MODE, config.getInteger(CONFIG_GENERATE_MODE));
        inputs.put(CONFIG_PROMPT, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_PROMPT), state)));
        inputs.put(CONFIG_LYRIC, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_LYRIC), state)));
        inputs.put(CONFIG_TAGS, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_TAGS), state)));
        inputs.put(CONFIG_TITLE, StrUtil.emptyToNull(AiWorkflowGraphParser.render(config.getString(CONFIG_TITLE), state)));
        inputs.put(CONFIG_MAKE_INSTRUMENTAL, config.getBoolean(CONFIG_MAKE_INSTRUMENTAL));
        inputs.values().removeIf(ObjUtil::isNull);
        return inputs;
    }

    @Override
    public AiWorkflowNodeResult execute(AiWorkflowNodeContext context, Map<String, Object> inputs) {
        // 1. 提交：与音乐页同一个 VO；模型（Suno 音乐模型）由音乐服务校验
        AiMusicGenerateReqVO reqVO = new AiMusicGenerateReqVO()
                .setModelId(AiWorkflowCreationNodeUtils.getLong(inputs, CONFIG_MODEL_ID))
                .setGenerateMode(inputs.get(CONFIG_GENERATE_MODE) instanceof Number
                        ? ((Number) inputs.get(CONFIG_GENERATE_MODE)).intValue() : null)
                .setPrompt((String) inputs.get(CONFIG_PROMPT))
                .setLyric((String) inputs.get(CONFIG_LYRIC))
                .setTags((String) inputs.get(CONFIG_TAGS))
                .setTitle((String) inputs.get(CONFIG_TITLE))
                .setMakeInstrumental((Boolean) inputs.get(CONFIG_MAKE_INSTRUMENTAL));
        AiWorkflowCreationNodeUtils.validateRequest(validator, reqVO, NAME);
        Long musicId = musicService.generateMusic(AiWorkflowCreationNodeUtils.getUserId(context), reqVO);
        // 已提交即可能计费：记录运行、节点与音乐记录的对应，超时、停止后节点没有输出时据此追查
        log.info("[execute][运行({}) 节点({}) 已提交音乐生成，音乐记录({})]", context.getRunId(), context.getNode().getId(), musicId);

        // 2. 等待结果：全部结束时返回已完成的各首；超时、停止时节点线程被中断
        List<AiMusicDO> musics = waitMusic(musicId);
        AiMusicDO first = musics.get(0);
        Map<String, Object> outputs = new LinkedHashMap<>();
        outputs.put(OUTPUT_MUSIC_ID, first.getId());
        outputs.put(OUTPUT_MUSIC_IDS, convertList(musics, AiMusicDO::getId));
        outputs.put(OUTPUT_URL, first.getAudioUrl());
        outputs.put(OUTPUT_URLS, convertList(musics, AiMusicDO::getAudioUrl));
        outputs.put(OUTPUT_TITLE, first.getTitle());
        outputs.put(OUTPUT_COVER_URL, first.getCoverUrl());
        outputs.put(OUTPUT_DURATION, first.getDuration());
        return AiWorkflowNodeResult.of(outputs);
    }

    /**
     * 等待音乐结果：每隔一个查询间隔查询一次 ai_music；查询中转、拆分、转存由音乐的同步任务完成
     *
     * @param musicId 占位行的音乐记录编号
     * @return 已完成的各首，按编号升序，至少一首
     */
    private List<AiMusicDO> waitMusic(Long musicId) {
        Duration pollInterval = aiProperties.getWorkflow().getMusic().getPollInterval();
        while (true) {
            // 提交失败时占位行已是已失败：先查询一次，不用等一个间隔
            List<AiMusicDO> musics = getFinishedMusicList(musicId);
            if (musics != null) {
                return musics;
            }
            AiWorkflowCreationNodeUtils.sleep(pollInterval, "等待音乐生成结果时被中断，音乐记录(" + musicId + ")可能稍后完成");
        }
    }

    /**
     * 查询一次音乐结果
     *
     * @param musicId 占位行的音乐记录编号
     * @return 全部结束时为已完成的各首；未结束时为 null
     */
    private List<AiMusicDO> getFinishedMusicList(Long musicId) {
        // 1. 占位行：未拆分时只有待处理、生成中是正常过渡（拆分在一个事务中写入 clip_id 与转存中 / 已失败）；
        // 未拆分就已失败的（提交失败、中转确认失败、超时）、或未拆分却是其它状态的，节点失败
        AiMusicDO music = musicService.getMusic(musicId);
        if (music == null) {
            throw exception(WORKFLOW_CREATION_FAIL, NAME, "音乐记录(" + musicId + ")不存在");
        }
        if (music.getClipId() == null) {
            if (AiMusicStatusEnum.PENDING.getStatus().equals(music.getStatus())
                    || AiMusicStatusEnum.IN_PROGRESS.getStatus().equals(music.getStatus())) {
                return null;
            }
            String reason = AiMusicStatusEnum.FAIL.getStatus().equals(music.getStatus())
                    ? StrUtil.blankToDefault(music.getErrorMessage(), "未知原因") : "已结束但没有拆分出歌曲";
            throw exception(WORKFLOW_CREATION_FAIL, NAME, reason + "（音乐记录 " + musicId + "）");
        }
        // 2. 已拆分：同一任务的各首（按编号升序）与占位行在同一事务中写入，查不到说明已被删除，节点失败
        List<AiMusicDO> musics = musicService.getMusicListByTask(music.getProviderId(), music.getTaskId());
        if (CollUtil.isEmpty(musics)) {
            throw exception(WORKFLOW_CREATION_FAIL, NAME, "没有查到拆分出的歌曲（音乐记录 " + musicId + "）");
        }
        // 3. 各首都结束后，返回已完成且有音频地址的（编号与地址出自同一批）；没有可用的时节点失败
        if (CollUtil.anyMatch(musics, item -> !AiMusicStatusEnum.SUCCESS.getStatus().equals(item.getStatus())
                && !AiMusicStatusEnum.FAIL.getStatus().equals(item.getStatus()))) {
            return null;
        }
        List<AiMusicDO> successes = new ArrayList<>();
        for (AiMusicDO item : musics) {
            if (AiMusicStatusEnum.SUCCESS.getStatus().equals(item.getStatus()) && StrUtil.isNotBlank(item.getAudioUrl())) {
                successes.add(item);
            }
        }
        if (successes.isEmpty()) {
            AiMusicDO failed = CollUtil.findOne(musics, item -> AiMusicStatusEnum.FAIL.getStatus().equals(item.getStatus()));
            String reason = failed != null ? StrUtil.blankToDefault(failed.getErrorMessage(), "未知原因") : "已完成但没有音频地址";
            throw exception(WORKFLOW_CREATION_FAIL, NAME, reason + "（音乐记录 " + musicId + "）");
        }
        return successes;
    }

    @Override
    public Integer getTimeoutSeconds(AiWorkflowRunGraph.Node node) {
        return AiWorkflowCreationNodeUtils.getTimeoutSeconds(node, MUSIC_DEFAULT_TIMEOUT_SECONDS, MUSIC_MAX_TIMEOUT_SECONDS);
    }

    /**
     * 不重试：每次提交都会计费
     */
    @Override
    public int getMaxRetries(AiWorkflowRunGraph.Node node) {
        return 0;
    }

}
