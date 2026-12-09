package cn.iocoder.yudao.module.pay.service.demo;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.pay.controller.admin.demo.vo.withdraw.PayDemoWithdrawCreateReqVO;
import cn.iocoder.yudao.module.pay.dal.dataobject.demo.PayDemoWithdrawDO;

import jakarta.validation.Valid;

/**
 * 示例提现单 Service 接口
 *
 * @author jason
 */
public interface PayDemoWithdrawService {

    /**
     * 新增示例提现单
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createDemoWithdraw(@Valid PayDemoWithdrawCreateReqVO createReqVO);

    /**
     * 提现单转账
     *
     * @param id 提现单编号
     * @param userId 用户编号
     * @return 转账编号
     */
    Long transferDemoWithdraw(Long id, Long userId);

    /**
     * 查询示例提现单分页
     *
     * @param pageReqVO 分页查询参数
     * @return 示例提现单分页
     */
    PageResult<PayDemoWithdrawDO> getDemoWithdrawPage(PageParam pageReqVO);

    /**
     * 更新示例提现单的转账状态
     *
     * @param id 编号
     * @param payTransferId 转账单编号
     */
    void updateDemoWithdrawTransferred(Long id, Long payTransferId);

}
