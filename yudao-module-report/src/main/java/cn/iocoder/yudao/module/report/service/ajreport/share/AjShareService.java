package cn.iocoder.yudao.module.report.service.ajreport.share;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareCreateRespVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjShareDelayReqVO;
import cn.iocoder.yudao.module.report.controller.admin.ajreport.share.vo.AjSharePageReqVO;
import cn.iocoder.yudao.module.report.dal.dataobject.ajreport.share.AjShareDO;
import jakarta.validation.Valid;

import java.util.List;

/**
 * AJ 报表分享 Service 接口（管理端）
 *
 * @author 芋道源码
 */
public interface AjShareService {

    /**
     * 创建分享：按报表类型要求大屏、Excel、Word 或 PDF 的分享权限
     *
     * @param createReqVO 创建信息
     * @return 分享编码、链接、分享码（仅此一次）、有效期
     */
    AjShareCreateRespVO createShare(@Valid AjShareCreateReqVO createReqVO);

    /**
     * 获得分享分页，含已过期的分享；已删除（撤销）的不返回
     *
     * @param pageReqVO 分页查询
     * @return 分享分页
     */
    PageResult<AjShareDO> getSharePage(AjSharePageReqVO pageReqVO);

    /**
     * 延期：在原过期时间上顺延，不改令牌种子，已签发的访问令牌继续可用
     *
     * @param delayReqVO 延期信息
     */
    void delayShare(@Valid AjShareDelayReqVO delayReqVO);

    /**
     * 删除分享（逻辑删除，即撤销）；已签发的访问令牌在下一次请求时失效
     *
     * @param id 编号
     */
    void deleteShare(Long id);

    /**
     * 批量删除分享，同一个事务；任一编号不存在时整批回滚
     *
     * @param ids 编号数组
     */
    void deleteShareList(List<Long> ids);

    /**
     * 撤销报表的全部分享（逻辑删除），删除报表时在同一个事务里调用；不做权限判断
     *
     * @param reportCode 报表编码
     */
    void deleteShareListByReportCode(String reportCode);

}
