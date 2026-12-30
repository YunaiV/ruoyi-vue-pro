package cn.iocoder.yudao.module.mes.service.wm.miscissue;

import cn.iocoder.yudao.module.mes.controller.admin.wm.miscissue.vo.line.MesWmMiscIssueLineSaveReqVO;

/**
 * MES 杂项出库明细 Service 接口
 */
public interface MesWmMiscIssueDetailService {

    /**
     * 新增杂项出库明细
     *
     * @param createReqVO 创建信息
     * @return 编号
     */
    Long createMiscIssueDetail(MesWmMiscIssueLineSaveReqVO createReqVO);

    /**
     * 更新杂项出库明细
     *
     * @param updateReqVO 更新信息
     */
    void updateMiscIssueDetail(MesWmMiscIssueLineSaveReqVO updateReqVO);

    /**
     * 按出库单编号删除杂项出库明细
     *
     * @param issueId 出库单 ID
     */
    void deleteMiscIssueDetailByIssueId(Long issueId);

    /**
     * 按行编号删除杂项出库明细
     *
     * @param lineId 行ID
     */
    void deleteMiscIssueDetailByLineId(Long lineId);

    /**
     * 校验杂项出库明细是否存在
     *
     * @param id 编号
     */
    void validateMiscIssueDetailExists(Long id);

}
