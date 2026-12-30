package cn.iocoder.yudao.module.tms.service.md.cert;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpirePageReqVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertExpireRespVO;
import cn.iocoder.yudao.module.tms.controller.admin.md.cert.vo.TmsCertSaveReqVO;
import cn.iocoder.yudao.module.tms.dal.dataobject.md.cert.TmsCertDO;
import cn.iocoder.yudao.module.tms.enums.md.TmsCertOwnerTypeEnum;
import cn.iocoder.yudao.module.tms.service.md.cert.bo.TmsCertStateBO;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * TMS 运力证照 Service 接口
 *
 * @author 芋道源码
 */
public interface TmsCertService {

    /**
     * 临期天数
     */
    int EXPIRING_DAYS = 30;

    /**
     * 创建证照；同一对象的同类型证照只保留一份，续期时更新到期日期、附件
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createCert(@Valid TmsCertSaveReqVO createReqVO);

    /**
     * 更新证照，不能修改归属对象和类型
     *
     * @param updateReqVO 更新信息
     */
    void updateCert(@Valid TmsCertSaveReqVO updateReqVO);

    /**
     * 删除证照，已过期的不能删除
     *
     * @param id 编号
     */
    void deleteCert(Long id);

    /**
     * 删除归属对象的全部证照
     *
     * @param ownerType 归属类型
     * @param ownerId 归属对象编号
     */
    void deleteCertListByOwner(Integer ownerType, Long ownerId);

    /**
     * 获得归属对象的证照列表
     *
     * @param ownerType 归属类型
     * @param ownerId 归属对象编号
     * @return 证照列表
     */
    List<TmsCertDO> getCertList(Integer ownerType, Long ownerId);

    /**
     * 计算单张证照的状态
     *
     * @param cert 证照
     * @param checkDate 检查日期
     * @return 证照状态，参见 TmsCertStateEnum 枚举
     */
    Integer getCertState(TmsCertDO cert, LocalDate checkDate);

    /**
     * 计算归属对象的证照状态
     *
     * @param ownerType 归属类型
     * @param ownerIds 归属对象编号数组
     * @param trailerIds 其中的挂车编号数组
     * @param checkDate 检查日期
     * @return 证照状态 Map，key 为归属对象编号
     */
    Map<Long, TmsCertStateBO> getCertStateMap(TmsCertOwnerTypeEnum ownerType, Collection<Long> ownerIds,
                                              Collection<Long> trailerIds, LocalDate checkDate);

    /**
     * 获得证照到期预警列表，已过期在前，其后按剩余天数升序
     *
     * @param reqVO 查询条件；状态为空时返回已过期、临期
     * @return 预警列表
     */
    List<TmsCertExpireRespVO> getCertExpireList(TmsCertExpirePageReqVO reqVO);

    /**
     * 获得证照到期预警分页
     *
     * @param pageReqVO 分页查询
     * @return 预警分页
     */
    PageResult<TmsCertExpireRespVO> getCertExpirePage(TmsCertExpirePageReqVO pageReqVO);

}
