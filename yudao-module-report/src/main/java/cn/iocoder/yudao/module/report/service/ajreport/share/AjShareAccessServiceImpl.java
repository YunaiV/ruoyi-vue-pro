package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardChartReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.dashboard.vo.AjDashboardObjectVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareInfoRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareVerifyReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareVerifyRespVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.report.AjReportDO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import cn.iocoder.yudao.module.report.dal.mysql.ajreport.share.AjShareMapper;
import cn.iocoder.yudao.module.report.dal.redis.ajreport.AjShareVerifyRedisDAO;
import cn.iocoder.yudao.module.report.enums.ajreport.report.AjReportTypeEnum;
import cn.iocoder.yudao.module.report.framework.ajreport.config.AjReportProperties;
import cn.iocoder.yudao.module.report.framework.ajreport.core.share.AjShareTokenService;
import cn.iocoder.yudao.module.report.service.ajreport.dashboard.AjDashboardService;
import cn.iocoder.yudao.module.report.service.ajreport.report.AjReportService;
import com.alibaba.fastjson.JSONObject;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.report.enums.ErrorCodeConstants.*;

/**
 * AJ 报表分享 Service 实现类（匿名访问端）
 *
 * 安全约定：
 * 1. 每次匿名请求都重新查库校验，任何一项不满足统一返回 {@code AJ_SHARE_LINK_INVALID}，不区分原因
 * 2. 分享码用常量时间比较；输错次数在 Redis 里按分享编码计数，超限后锁定
 * 3. 大屏取数的数据集必须是该报表已保存组件引用的数据集
 *
 * @author 芋道源码
 */
@Service
public class AjShareAccessServiceImpl implements AjShareAccessService {

    // TODO @AI：跨模块调用 service；
    @Resource
    private AjShareMapper shareMapper;
    @Resource
    private AjReportService reportService;
    @Resource
    private AjDashboardService dashboardService;
    @Resource
    private AjShareTokenService shareTokenService;

    @Resource
    private AjShareVerifyRedisDAO shareVerifyRedisDAO;

    @Resource
    private AjReportProperties properties;

    // TODO @AI：是不是直接 Controller 干就行了；
    @Override
    public AjShareInfoRespVO getShareInfo(String shareCode) {
        AjShareDO share = getAvailableShare(shareCode);
        AjReportDO report = getAvailableReport(share);
        return new AjShareInfoRespVO(report.getType(), report.getName(),
                StrUtil.isNotEmpty(share.getPassword()));
    }

    @Override
    public AjShareVerifyRespVO verify(AjShareVerifyReqVO reqVO) {
        // 1. 校验分享、报表可用
        AjShareDO share = getAvailableShare(reqVO.getCode());
        AjReportDO report = getAvailableReport(share);

        // 2. 校验分享码：有分享码才校验，先看是否已锁定，再常量时间比较
        if (StrUtil.isNotEmpty(share.getPassword())) {
            int maxFailures = properties.getShare().getVerifyMaxFailures();
            if (shareVerifyRedisDAO.getFailureCount(share.getCode()) >= maxFailures) {
                throw exception(AJ_SHARE_VERIFY_LOCKED); // 锁定期间，即使分享码正确也拒绝
            }
            if (!constantTimeEquals(share.getPassword(), reqVO.getPassword())) {
                long failures = shareVerifyRedisDAO.increaseFailure(share.getCode(), maxFailures,
                        properties.getShare().getVerifyLockSeconds());
                throw exception(failures >= maxFailures ? AJ_SHARE_VERIFY_LOCKED : AJ_SHARE_VERIFY_FAILED);
            }
            shareVerifyRedisDAO.clearFailure(share.getCode());
        }

        // 3. 签发访问令牌：不晚于分享本身的过期时间
        long ttl = shareTokenService.resolveTtlSeconds(share);
        if (ttl <= 0) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return new AjShareVerifyRespVO(shareTokenService.createAccessToken(share, report.getId(), ttl), ttl);
    }

    @Override
    public AjShareDO validateAccess(String accessToken, String expectedReportType) {
        // 1. 解析访问令牌
        AjShareTokenService.Payload payload = shareTokenService.parseAccessToken(accessToken);
        if (payload == null) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }

        // 2.1 校验分享仍可用，且与令牌一致
        AjShareDO share = shareMapper.selectById(payload.getShareId());
        if (!isShareAvailable(share)
                || ObjUtil.notEqual(share.getCode(), payload.getShareCode())
                || ObjUtil.notEqual(share.getReportCode(), payload.getReportCode())
                || !constantTimeEquals(AjShareTokenService.digestSeed(share.getTokenSeed()), payload.getSeed())) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        // 2.2 校验报表仍可用，且与令牌、期望类型一致
        AjReportDO report = getAvailableReport(share);
        if (ObjUtil.notEqual(report.getId(), payload.getReportId())
                || ObjUtil.notEqual(report.getType(), expectedReportType)) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return share;
    }

    @Override
    public AjDashboardObjectVO getDashboard(String accessToken) {
        AjShareDO share = validateAccess(accessToken, AjReportTypeEnum.SCREEN.getType());
        return dashboardService.getDashboard(share.getReportCode());
    }

    @Override
    public List<JSONObject> getDashboardData(String accessToken, AjDashboardChartReqVO reqVO) {
        // 1.1 校验访问令牌
        AjShareDO share = validateAccess(accessToken, AjReportTypeEnum.SCREEN.getType());
        // 1.2 校验数据集：必须是该报表已保存组件引用的数据集
        Set<String> setCodes = dashboardService.getReferencedSetCodes(share.getReportCode());
        if (reqVO.getSetCode() == null || !setCodes.contains(reqVO.getSetCode())) {
            throw exception(AJ_SHARE_DATA_SET_NOT_ALLOWED);
        }

        // 2. 取数
        return dashboardService.getChartData(reqVO);
    }

    /**
     * 按分享编码取可用的分享：存在（未逻辑删除）、未过期；否则统一抛「链接已失效」
     */
    private AjShareDO getAvailableShare(String shareCode) {
        AjShareDO share = StrUtil.isEmpty(shareCode) ? null : shareMapper.selectByCode(shareCode);
        if (!isShareAvailable(share)) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return share;
    }

    /**
     * 分享没有启停状态：已删除（撤销）的查不到，即为 null；只需再判断是否过期
     */
    private static boolean isShareAvailable(AjShareDO share) {
        return share != null
                && share.getExpireTime() != null && share.getExpireTime().isAfter(LocalDateTime.now());
    }

    /**
     * 取分享对应的可用报表：存在且启用；否则统一抛「链接已失效」
     */
    // TODO @AI：isdisable
    private AjReportDO getAvailableReport(AjShareDO share) {
        AjReportDO report = reportService.getReportByCode(share.getReportCode());
        if (report == null || !CommonStatusEnum.isEnable(report.getStatus())) {
            throw exception(AJ_SHARE_LINK_INVALID);
        }
        return report;
    }

    // TODO @AI：为什么不直接使用 equals 噢？
    private static boolean constantTimeEquals(String expected, String actual) {
        return MessageDigest.isEqual(StrUtil.nullToEmpty(expected).getBytes(StandardCharsets.UTF_8),
                StrUtil.nullToEmpty(actual).getBytes(StandardCharsets.UTF_8));
    }

}
