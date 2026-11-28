package cn.iocoder.yudao.module.ai.service.requestlog;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogPageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.AiRequestLogStatisticsRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageDetailRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageReqVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageSummaryRespVO;
import cn.iocoder.yudao.module.ai.controller.admin.requestlog.vo.usage.AiUsageTrendRespVO;
import cn.iocoder.yudao.module.ai.dal.dataobject.model.AiModelDO;
import cn.iocoder.yudao.module.ai.dal.dataobject.requestlog.AiRequestLogDO;
import cn.iocoder.yudao.module.ai.enums.requestlog.AiRequestLogBizTypeEnum;
import cn.iocoder.yudao.module.ai.service.requestlog.dto.AiRequestLogCreateReqDTO;
import org.springframework.ai.chat.model.ChatResponse;

import java.util.List;

/**
 * AI 请求日志 Service 接口
 *
 * @author 芋道源码
 */
public interface AiRequestLogService {

    /**
     * 构建请求日志的创建快照，在调用模型前执行
     *
     * 捕获当前租户、开始时间，以及调用时的平台、模型快照
     *
     * @param requestId 请求编号，服务端生成的本地 UUID
     * @param userId    用户编号
     * @param bizType   业务类型
     * @param bizId     业务编号
     * @param model     模型
     * @return 请求日志的创建快照
     */
    AiRequestLogCreateReqDTO buildCreateReqDTO(String requestId, Long userId, AiRequestLogBizTypeEnum bizType, Long bizId, AiModelDO model);

    /**
     * 根据模型响应（同步结果或流式 chunk），设置创建快照的用量与响应元数据；只修改内存中的快照，不写数据库
     *
     * null / EmptyUsage 不覆盖已有用量；有效用量整体替换，不逐块累加；解析失败不影响生成。
     * 请求日志创建后，不再设置
     *
     * @param createReqDTO 请求日志的创建快照
     * @param response     模型响应
     */
    void setCreateReqDTO(AiRequestLogCreateReqDTO createReqDTO, ChatResponse response);

    /**
     * 创建请求日志
     *
     * 在独立事务中写入，业务事务回滚时日志仍保留；仅供内部计量使用，不对外开放 HTTP 接口
     *
     * @param createReqDTO 请求日志的创建快照，调用方需设置状态、错误信息
     */
    void createRequestLog(AiRequestLogCreateReqDTO createReqDTO);

    /**
     * 异步创建请求日志：后台线程写入，失败时只记录错误日志、不抛出；用于业务主流程已结束、计量失败不应影响结果的场景
     *
     * 注意：线程池拒绝任务时，{@link org.springframework.core.task.TaskRejectedException} 在调用线程抛出，调用方需自行捕获
     *
     * @param createReqDTO 请求日志的创建快照，调用方需设置状态、错误信息；提交后不再修改
     */
    void createRequestLogAsync(AiRequestLogCreateReqDTO createReqDTO);

    /**
     * 获得请求日志
     *
     * @param id 编号
     * @return 请求日志
     */
    AiRequestLogDO getRequestLog(Long id);

    /**
     * 获得请求日志分页
     *
     * @param pageReqVO 分页查询
     * @return 请求日志分页
     */
    PageResult<AiRequestLogDO> getRequestLogPage(AiRequestLogPageReqVO pageReqVO);

    /**
     * 获得请求日志统计
     *
     * 统计所有匹配筛选条件的记录，不受分页参数影响
     *
     * @param pageReqVO 筛选条件，与分页查询一致
     * @return 请求日志统计
     */
    AiRequestLogStatisticsRespVO getRequestLogStatistics(AiRequestLogPageReqVO pageReqVO);

    // ========== 用量分析 ==========
    // TODO DONE @AI：融合到 requestlog service 里呀。（AiUsageService 已并入；请求、成功失败、Token、耗时、活跃用户与会话数走请求日志，消息数仍查会话消息）

    /**
     * 获得用量汇总
     *
     * 消息数来自会话消息；其余指标（含活跃用户、会话数）来自对话业务类型的请求日志
     *
     * @param reqVO 筛选条件
     * @return 用量汇总；范围内无记录时各计数为 0
     */
    AiUsageSummaryRespVO getUsageSummary(AiUsageReqVO reqVO);

    /**
     * 获得用量趋势：默认按日，时间范围不超过 2 天时可按小时；没有数据的日期或小时补 0
     *
     * 未传时间范围时默认最近 7 天
     *
     * @param reqVO 筛选条件
     * @return 按时间升序的趋势
     */
    List<AiUsageTrendRespVO> getUsageTrendList(AiUsageReqVO reqVO);

    /**
     * 获得用量明细分页：按用户、Agent、模型或日期分组
     *
     * 消息侧与请求侧任一出现的分组都会返回；默认按消息数倒序，按日期分组时按日期倒序
     *
     * @param reqVO 筛选条件、维度与分页参数；pageSize 为 -1 时不分页
     * @return 用量明细分页
     */
    PageResult<AiUsageDetailRespVO> getUsageDetailPage(AiUsageReqVO reqVO);

}
