package cn.iocoder.yudao.module.tms.service.portal.shipper;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementConfirmReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementDisputeReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementItemPageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementItemRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.portal.shipper.vo.ShipperPortalStatementPageReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.finance.statement.TmsStatementDO;
import jakarta.validation.Valid;

/**
 * 货主端运费对账 Service 接口
 *
 * 只能访问当前货主已确认入账的应收对账单
 *
 * @author 芋道源码
 */
public interface ShipperPortalStatementService {

    /**
     * 获得自己的对账单；其他货主、未确认入账的对账单与不存在时一致
     *
     * @param id 编号
     * @param userId 登录用户编号
     * @return 对账单
     */
    TmsStatementDO getStatement(Long id, Long userId);

    /**
     * 获得自己的对账单分页
     *
     * @param pageReqVO 分页查询
     * @param userId 登录用户编号
     * @return 对账单分页
     */
    PageResult<TmsStatementDO> getStatementPage(ShipperPortalStatementPageReqVO pageReqVO, Long userId);

    /**
     * 获得自己对账单的明细分页
     *
     * @param pageReqVO 分页查询
     * @param userId 登录用户编号
     * @return 明细分页
     */
    PageResult<ShipperPortalStatementItemRespVO> getStatementItemPage(
            ShipperPortalStatementItemPageReqVO pageReqVO, Long userId);

    /**
     * 确认对账单
     *
     * @param reqVO 确认信息
     * @param userId 登录用户编号
     */
    void confirmStatement(@Valid ShipperPortalStatementConfirmReqVO reqVO, Long userId);

    /**
     * 对对账单提出异议
     *
     * @param reqVO 异议信息
     * @param userId 登录用户编号
     */
    void disputeStatement(@Valid ShipperPortalStatementDisputeReqVO reqVO, Long userId);

}
