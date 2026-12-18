package cn.iocoder.yudao.module.crm.service.contract;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.crm.controller.admin.contract.vo.contract.CrmContractPageReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.contract.vo.contract.CrmContractSaveReqVO;
import cn.iocoder.yudao.module.crm.controller.admin.contract.vo.contract.CrmContractTransferReqVO;
import cn.iocoder.yudao.module.crm.dal.dataobject.business.CrmBusinessDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.contract.CrmContractProductDO;
import cn.iocoder.yudao.module.crm.dal.dataobject.customer.CrmCustomerDO;
import jakarta.validation.Valid;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertMap;

/**
 * CRM 合同 Service 接口
 *
 * @author dhb52
 */
public interface CrmContractService {

    /**
     * 新增合同
     *
     * @param createReqVO 新增信息
     * @param userId      用户编号
     * @return 编号
     */
    Long createContract(@Valid CrmContractSaveReqVO createReqVO, Long userId);

    /**
     * 更新合同
     *
     * @param updateReqVO 更新信息
     */
    void updateContract(@Valid CrmContractSaveReqVO updateReqVO);

    /**
     * 删除合同
     *
     * @param id 编号
     */
    void deleteContract(Long id);

    /**
     * 转移合同
     *
     * @param reqVO  转移请求
     * @param userId 用户编号
     */
    void transferContract(CrmContractTransferReqVO reqVO, Long userId);

    /**
     * 更新合同相关的跟进信息
     *
     * @param id                 合同编号
     * @param contactNextTime    下次联系时间
     * @param contactLastContent 最后联系内容
     */
    void updateContractFollowUp(Long id, LocalDateTime contactNextTime, String contactLastContent);

    /**
     * 提交合同审批，发起合同审批流程
     *
     * @param id     合同编号
     * @param userId 用户编号
     */
    void submitContract(Long id, Long userId);

    /**
     * 更新合同流程审批结果
     *
     * @param id        合同编号
     * @param bpmResult BPM 流程实例的状态
     */
    void updateContractAuditStatus(Long id, Integer bpmResult);

    /**
     * 查询合同
     *
     * @param id 编号
     * @return 合同
     */
    CrmContractDO getContract(Long id);

    /**
     * 校验合同存在，不存在则抛出业务异常
     *
     * @param id 编号
     * @return 合同
     */
    CrmContractDO validateContract(Long id);

    /**
     * 按编号查询合同列表
     *
     * @param ids 编号数组
     * @return 合同列表
     */
    List<CrmContractDO> getContractList(Collection<Long> ids);

    /**
     * 查询指定编号的合同 Map
     *
     * @param ids 编号数组
     * @return 合同 Map，key 为合同编号
     */
    default Map<Long, CrmContractDO> getContractMap(Collection<Long> ids) {
        return convertMap(getContractList(ids), CrmContractDO::getId);
    }

    /**
     * 查询合同分页
     *
     * 数据权限：基于 {@link CrmContractDO} 读取
     *
     * @param pageReqVO 分页查询
     * @param userId    用户编号
     * @return 合同分页
     */
    PageResult<CrmContractDO> getContractPage(CrmContractPageReqVO pageReqVO, Long userId);

    /**
     * 查询指定客户的合同分页
     *
     * 数据权限：基于 {@link CrmCustomerDO} 读取
     *
     * @param pageReqVO 分页查询
     * @return 合同分页
     */
    PageResult<CrmContractDO> getContractPageByCustomerId(CrmContractPageReqVO pageReqVO);

    /**
     * 查询指定商机的合同分页
     *
     * 数据权限：基于 {@link CrmBusinessDO} 读取
     *
     * @param pageReqVO 分页查询
     * @return 合同分页
     */
    PageResult<CrmContractDO> getContractPageByBusinessId(CrmContractPageReqVO pageReqVO);

    /**
     * 查询指定联系人（客户签约人）的合同数量
     *
     * @param contactId 联系人编号
     * @return 合同数量
     */
    Long getContractCountByContactId(Long contactId);

    /**
     * 查询指定客户的合同数量
     *
     * @param customerId 客户编号
     * @return 合同数量
     */
    Long getContractCountByCustomerId(Long customerId);

    /**
     * 查询指定商机的合同数量
     *
     * @param businessId 商机编号
     * @return 合同数量
     */
    Long getContractCountByBusinessId(Long businessId);

    /**
     * 查询指定合同的产品列表
     *
     * @param contractId 合同编号
     * @return 合同产品列表
     */
    List<CrmContractProductDO> getContractProductListByContractId(Long contractId);

    /**
     * 查询引用指定产品的合同产品数量
     *
     * @param productId 产品编号
     * @return 合同产品数量
     */
    Long getContractProductCountByProductId(Long productId);

    /**
     * 查询待审核合同数量
     *
     * @param userId 用户编号
     * @return 待审核合同数量
     */
    Long getAuditContractCount(Long userId);

    /**
     * 查询即将到期（提醒）的合同数量
     *
     * @param userId 用户编号
     * @return 即将到期的合同数量
     */
    Long getRemindContractCount(Long userId);

    /**
     * 查询指定客户、指定负责人的合同列表
     *
     * @param customerId  客户编号
     * @param ownerUserId 负责人编号
     * @return 合同列表
     */
    List<CrmContractDO> getContractListByCustomerIdAndOwnerUserId(Long customerId, Long ownerUserId);

}
