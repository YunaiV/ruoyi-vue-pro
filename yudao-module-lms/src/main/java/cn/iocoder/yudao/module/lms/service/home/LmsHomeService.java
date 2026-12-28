package cn.iocoder.yudao.module.lms.service.home;

import cn.iocoder.yudao.module.lms.controller.admin.home.vo.LmsHomeSummaryRespVO;

/**
 * LMS 培训首页 Service 接口
 *
 * @author 芋道源码
 */
public interface LmsHomeService {

    /**
     * 查询培训首页汇总
     *
     * @return 首页汇总
     */
    LmsHomeSummaryRespVO getHomeSummary();

}
