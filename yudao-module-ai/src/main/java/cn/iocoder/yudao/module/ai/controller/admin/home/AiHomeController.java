package cn.iocoder.yudao.module.ai.controller.admin.home;

import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.util.collection.MapUtils;
import cn.iocoder.yudao.module.ai.controller.admin.home.vo.AiHomeUsageRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageDetailRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.agent.AiAgentDO;
import cn.iocoder.yudao.module.ai.service.agent.AiAgentService;
import cn.iocoder.yudao.module.ai.service.requestlog.AiUsageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;
import static cn.iocoder.yudao.framework.common.pojo.CommonResult.success;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertList;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.getDayBeginTime;
import static cn.iocoder.yudao.framework.common.util.date.LocalDateTimeUtils.getDayEndTime;
import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

/**
 * 管理后台 - AI 首页 Controller
 *
 * @author 芋道源码
 */
@Tag(name = "管理后台 - AI 首页")
@RestController
@RequestMapping("/ai/home")
@Validated
public class AiHomeController {

    /**
     * 使用概览支持的统计天数
     */
    // TODO @AI：不用限制；
    private static final List<Integer> USAGE_DAYS = Arrays.asList(7, 14, 30);

    @Resource
    private AiUsageService usageService;
    @Resource
    private AiAgentService agentService;

    @GetMapping("/usage-my")
    @Operation(summary = "获得【我的】使用概览",
            description = "只统计当前登录用户，不需要用量分析权限；复用用量分析的汇总、趋势、按 Agent 明细")
    @Parameter(name = "days", description = "统计天数，含今天：7、14、30", example = "7")
    public CommonResult<AiHomeUsageRespVO> getUsageMy(@RequestParam(value = "days", defaultValue = "7") Integer days) {
        if (!USAGE_DAYS.contains(days)) {
            throw invalidParamException("统计天数只支持 7、14、30");
        }
        // 1. 时间范围：含今天的最近 days 天；上一周期为紧邻的前 days 天。用户范围固定为当前登录用户
        Long userId = getLoginUserId();
        LocalDateTime endTime = getDayEndTime(LocalDateTime.now());
        LocalDateTime beginTime = getDayBeginTime(endTime.minusDays(days - 1L));

        // 2.1 汇总：本周期，以及上一周期的会话数（对话请求日志去重）、消息数（消息表）
        AiUsageSummaryRespVO summary = usageService.getUsageSummary(buildUsageReqVO(userId, beginTime, endTime));
        AiUsageSummaryRespVO previousSummary = usageService.getUsageSummary(
                buildUsageReqVO(userId, beginTime.minusDays(days), endTime.minusDays(days)));
        // 2.2 趋势：按日
        List<AiHomeUsageRespVO.Trend> trends = convertList(
                usageService.getUsageTrendList(buildUsageReqVO(userId, beginTime, endTime)),
                trend -> new AiHomeUsageRespVO.Trend().setTime(trend.getTime())
                        .setSessionCount(trend.getSessionCount()).setMessageCount(trend.getMessageCount()));
        // 2.3 按 Agent：只保留有消息的 Agent；名称、头像只取当前用户可用的 Agent，避免暴露已不可见的 Agent 信息
        // TODO @AI：链式调用；
        AiUsageReqVO agentReqVO = buildUsageReqVO(userId, beginTime, endTime);
        agentReqVO.setDimension(AiUsageReqVO.DIMENSION_AGENT);
        agentReqVO.setPageSize(PageParam.PAGE_SIZE_NONE);
        List<AiUsageDetailRespVO> agentDetails = filterList(usageService.getUsageDetailPage(agentReqVO).getList(),
                detail -> detail.getMessageCount() > 0);
        Map<Long, AiAgentDO> agentMap = convertMap(agentService.getUsableAgentList(userId), AiAgentDO::getId);
        List<AiHomeUsageRespVO.Agent> agents = convertList(agentDetails, detail -> {
            AiHomeUsageRespVO.Agent agent = new AiHomeUsageRespVO.Agent().setAgentId(detail.getAgentId())
                    .setSessionCount(detail.getSessionCount()).setMessageCount(detail.getMessageCount());
            MapUtils.findAndThen(agentMap, detail.getAgentId(), agentDO ->
                    agent.setAgentName(agentDO.getName()).setAgentAvatar(agentDO.getAvatar()));
            return agent;
        });

        // 3. 拼接返回
        // TODO @AI：beanutils 可以么？简化下赋值？
        return success(new AiHomeUsageRespVO().setDays(days).setBeginTime(beginTime).setEndTime(endTime)
                .setSessionCount(summary.getSessionCount()).setMessageCount(summary.getMessageCount())
                .setPreviousSessionCount(previousSummary.getSessionCount())
                .setPreviousMessageCount(previousSummary.getMessageCount())
                .setRequestCount(summary.getRequestCount())
                .setInputTokens(summary.getInputTokens()).setOutputTokens(summary.getOutputTokens())
                .setTotalTokens(summary.getTotalTokens()).setUnknownUsageCount(summary.getUnknownUsageCount())
                .setTrends(trends).setAgents(agents));
    }

    private static AiUsageReqVO buildUsageReqVO(Long userId, LocalDateTime beginTime, LocalDateTime endTime) {
        AiUsageReqVO reqVO = new AiUsageReqVO();
        reqVO.setUserId(userId);
        reqVO.setBeginTime(new LocalDateTime[]{beginTime, endTime});
        return reqVO;
    }

}
