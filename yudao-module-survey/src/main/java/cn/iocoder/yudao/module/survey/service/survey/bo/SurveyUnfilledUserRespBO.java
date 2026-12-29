package cn.iocoder.yudao.module.survey.service.survey.bo;

import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.List;

/**
 * 内部问卷的未填情况
 *
 * @author 芋道源码
 */
@Data
@AllArgsConstructor
public class SurveyUnfilledUserRespBO {

    /**
     * 应填人数
     */
    private Integer respondentCount;
    /**
     * 未填的员工
     */
    private List<AdminUserRespDTO> users;

}
