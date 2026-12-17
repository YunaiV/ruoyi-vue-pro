package cn.iocoder.yudao.module.ai1.dal.mysql.requestlog;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.map.MapUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.mybatis.core.mapper.BaseMapperX;
import cn.iocoder.yudao.framework.mybatis.core.query.QueryWrapperX;
import cn.iocoder.yudao.module.ai1.controller.admin.requestlog.vo.AiRequestLogPageReqVO;
import cn.iocoder.yudao.module.ai1.controller.admin.requestlog.vo.AiRequestLogStatisticsRespVO;
import cn.iocoder.yudao.module.ai1.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai1.enums.requestlog.AiRequestLogStatusEnum;
import org.apache.ibatis.annotations.Mapper;

import java.util.Map;

/**
 * AI 请求日志 Mapper
 *
 * @author 芋道源码
 */
@Mapper
public interface AiRequestLogMapper extends BaseMapperX<AiRequestLogDO> {

    /**
     * 请求统计列：请求数、成功 / 失败 / 取消数、已知 Token 合计、用量已知条数
     *
     * 合计 Token 只在输入、输出都已知时落库，因此 total_tokens 非空即用量已知
     */
    String REQUEST_COLUMNS = "COUNT(*) AS request_count, "
            + "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.SUCCESS.getStatus() + " THEN 1 ELSE 0 END) AS success_count, "
            + "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.FAIL.getStatus() + " THEN 1 ELSE 0 END) AS fail_count, "
            + "SUM(CASE WHEN status = " + AiRequestLogStatusEnum.CANCEL.getStatus() + " THEN 1 ELSE 0 END) AS cancel_count, "
            + "SUM(input_tokens) AS input_tokens, SUM(output_tokens) AS output_tokens, "
            + "SUM(total_tokens) AS total_tokens, COUNT(total_tokens) AS known_usage_count";

    default PageResult<AiRequestLogDO> selectPage(AiRequestLogPageReqVO reqVO) {
        return selectPage(reqVO, buildQueryWrapper(reqVO).orderByDesc("id"));
    }

    default AiRequestLogStatisticsRespVO selectStatistics(AiRequestLogPageReqVO reqVO) {
        // SQL 聚合查询：与分页使用相同的筛选条件
        QueryWrapperX<AiRequestLogDO> queryWrapper = buildQueryWrapper(reqVO);
        queryWrapper.select(REQUEST_COLUMNS);
        // 转换数据：计数没有记录时为 0；SUM 没有已知值时为 null
        Map<String, Object> result = CollUtil.getFirst(selectMaps(queryWrapper));
        Long requestCount = MapUtil.getLong(result, "request_count", 0L);
        Long knownUsageCount = MapUtil.getLong(result, "known_usage_count", 0L);
        return new AiRequestLogStatisticsRespVO()
                .setRequestCount(requestCount)
                .setSuccessCount(MapUtil.getLong(result, "success_count", 0L))
                .setFailCount(MapUtil.getLong(result, "fail_count", 0L))
                .setCancelCount(MapUtil.getLong(result, "cancel_count", 0L))
                .setInputTokens(MapUtil.getLong(result, "input_tokens"))
                .setOutputTokens(MapUtil.getLong(result, "output_tokens"))
                .setTotalTokens(MapUtil.getLong(result, "total_tokens"))
                .setKnownUsageCount(knownUsageCount)
                .setUnknownUsageCount(requestCount - knownUsageCount);
    }

    default QueryWrapperX<AiRequestLogDO> buildQueryWrapper(AiRequestLogPageReqVO reqVO) {
        // 字符串精确匹配：eqIfPresent 只跳过 null，前端清空后的空白值转为 null，视为不筛选
        return new QueryWrapperX<AiRequestLogDO>()
                .eqIfPresent("request_id", StrUtil.blankToDefault(reqVO.getRequestId(), null))
                .eqIfPresent("user_id", reqVO.getUserId())
                .eqIfPresent("biz_type", reqVO.getBizType())
                .eqIfPresent("agent_id", reqVO.getAgentId())
                .eqIfPresent("session_id", reqVO.getSessionId())
                .eqIfPresent("platform", StrUtil.blankToDefault(reqVO.getPlatform(), null))
                .eqIfPresent("model_id", reqVO.getModelId())
                .likeIfPresent("model", reqVO.getModel())
                .eqIfPresent("status", reqVO.getStatus())
                .betweenIfPresent("begin_time", reqVO.getBeginTime());
    }

}
