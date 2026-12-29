package cn.iocoder.yudao.module.lms.service.study;

import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordCreateReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditRecordPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryPageReqVO;
import cn.iocoder.yudao.module.lms.controller.admin.study.vo.credit.LmsCreditSummaryRespVO;
import cn.iocoder.yudao.module.lms.dal.dataobject.study.LmsCreditRecordDO;

import java.util.List;

/**
 * LMS 年度学分 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsCreditRecordService {

    /**
     * 完课学分入账，每门课程每年最多一次，重复调用不重复入账
     *
     * @param enrollmentId 选课编号
     */
    void createCourseCreditRecord(Long enrollmentId);

    /**
     * 人工调整学分，正数为增加，负数为扣减
     *
     * @param createReqVO 调整信息
     * @return 流水编号
     */
    Long createManualCreditRecord(LmsCreditRecordCreateReqVO createReqVO);

    /**
     * 查询学分流水分页
     *
     * @param pageReqVO 分页查询
     * @return 学分流水分页
     */
    PageResult<LmsCreditRecordDO> getCreditRecordPage(LmsCreditRecordPageReqVO pageReqVO);

    /**
     * 查询年度学分汇总分页；导出复用该方法
     *
     * @param pageReqVO 分页查询
     * @return 汇总分页
     */
    PageResult<LmsCreditSummaryRespVO> getCreditSummaryPage(LmsCreditSummaryPageReqVO pageReqVO);

    /**
     * 查询学员的年度学分流水
     *
     * @param userId     学员用户编号
     * @param creditYear 归属年度
     * @return 学分流水列表
     */
    List<LmsCreditRecordDO> getCreditRecordList(Long userId, Integer creditYear);

}
