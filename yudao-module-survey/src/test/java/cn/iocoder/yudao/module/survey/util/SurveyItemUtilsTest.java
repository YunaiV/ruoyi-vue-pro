package cn.iocoder.yudao.module.survey.util;

import cn.iocoder.yudao.module.survey.dal.dataobject.answer.SurveyAnswerDO;
import cn.iocoder.yudao.module.survey.enums.answer.SurveySystemKeyEnum;
import cn.iocoder.yudao.module.survey.framework.engine.core.answer.SurveyItem;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.iocoder.yudao.framework.common.util.collection.CollectionUtils.filterList;
import static cn.iocoder.yudao.module.survey.service.answer.SurveyAnswerTestData.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SurveyItemUtils} 的单元测试类
 *
 * @author 芋道源码
 */
public class SurveyItemUtilsTest {

    @Test
    public void testBuildItemList_needScore() {
        // 准备参数
        SurveyAnswerDO answer = buildAnswer(VERSION, "q_1", choice("m"), "q_3", 10)
                .setTotalScore(BigDecimal.TEN);

        // 调用
        List<SurveyItem> scoreItems = SurveyItemUtils.buildItemList(answer, buildSchema(VERSION), true);
        List<SurveyItem> items = SurveyItemUtils.buildItemList(answer, buildSchema(VERSION), false);
        // 断言：只有需要计分时，才包含总分与维度
        String totalKey = SurveySystemKeyEnum.TOTAL.getKey();
        String dimKey = SurveySystemKeyEnum.DIM.getKey();
        Set<String> scoreKeys = convertSet(scoreItems, SurveyItem::getQuestionKey);
        assertTrue(scoreKeys.contains(totalKey));
        assertTrue(scoreKeys.contains(dimKey));
        Set<String> keys = convertSet(items, SurveyItem::getQuestionKey);
        assertFalse(keys.contains(totalKey));
        assertFalse(keys.contains(dimKey));
        // 断言：其余明细一致
        assertEquals(filterList(scoreItems, item -> !totalKey.equals(item.getQuestionKey())
                && !dimKey.equals(item.getQuestionKey())), items);
    }

}
