package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareDelayReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import jakarta.validation.Valid;

import java.util.List;

// TODO @AI：方法注释；
/**
 * AJ 报表分享 Service 接口（管理端）
 *
 * @author 芋道源码
 */
public interface AjShareService {

    /**
     * 创建分享：按报表类型要求大屏或 Excel 的分享权限
     *
     * @return 分享编码、链接、分享码（仅此一次）、有效期
     */
    AjShareCreateRespVO createShare(@Valid AjShareCreateReqVO createReqVO);

    PageResult<AjShareDO> getSharePage(AjSharePageReqVO pageReqVO);

    /**
     * 延期：在原过期时间上顺延，不改令牌种子，已签发的访问令牌继续可用
     */
    void delayShare(@Valid AjShareDelayReqVO delayReqVO);

    void deleteShare(Long id);

    void deleteShareList(List<Long> ids);

}
