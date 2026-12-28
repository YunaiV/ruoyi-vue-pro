package cn.iocoder.yudao.module.exam.service.home;

import cn.iocoder.yudao.module.exam.controller.admin.home.vo.ExamHomeRespVO;

/**
 * 考试首页 Service 接口
 *
 * 实时聚合，没有统计表；没有考试查询权限时，只查询待阅卷相关的数据
 *
 * @author 芋道源码
 */
public interface ExamHomeService {

    /**
     * 查询首页数据
     *
     * @param userId 用户编号
     * @return 首页数据
     */
    ExamHomeRespVO getHome(Long userId);

}
