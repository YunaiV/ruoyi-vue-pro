package cn.iocoder.yudao.framework.dict.validation;

import cn.iocoder.yudao.framework.common.biz.system.dict.DictDataCommonApi;
import cn.iocoder.yudao.framework.common.biz.system.dict.dto.DictDataRespDTO;
import cn.iocoder.yudao.framework.dict.core.DictFrameworkUtils;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static cn.iocoder.yudao.framework.test.core.util.RandomUtils.randomPojo;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * {@link InDictCollectionValidator} 的单元测试
 *
 * @author 芋道源码
 */
public class InDictCollectionValidatorTest extends BaseMockitoUnitTest {

    @Mock
    private DictDataCommonApi dictDataApi;
    @Mock
    private ConstraintValidatorContext context;

    private InDictCollectionValidator validator;

    @BeforeEach
    public void setUp() {
        DictFrameworkUtils.init(dictDataApi);
        DictFrameworkUtils.clearCache();
        // 初始化校验器
        InDict annotation = mock(InDict.class);
        when(annotation.type()).thenReturn("animal");
        validator = new InDictCollectionValidator();
        validator.initialize(annotation);
    }

    @Test
    public void testIsValid_nullOrEmpty() {
        // 调用，并断言
        assertTrue(validator.isValid(null, context));
        assertTrue(validator.isValid(Collections.emptyList(), context));
        // 断言：不查询字典，也不改提示语
        verifyNoInteractions(dictDataApi, context);
    }

    @Test
    public void testIsValid_ignoreCase() {
        // mock 方法
        mockDictData("cat", "dog");

        // 调用，并断言
        assertTrue(validator.isValid(Arrays.asList("CAT", "dog"), context));
    }

    @Test
    public void testIsValid_nullElement() {
        // mock 方法：字典值带 $ 和反斜线，提示语中要原样保留
        mockDictData("a$1", "b\\c");
        when(context.getDefaultConstraintMessageTemplate()).thenReturn("必须在指定范围 {value}");
        ConstraintValidatorContext.ConstraintViolationBuilder builder =
                mock(ConstraintValidatorContext.ConstraintViolationBuilder.class);
        when(context.buildConstraintViolationWithTemplate(eq("必须在指定范围 [a$1, b\\c]"))).thenReturn(builder);

        // 调用，并断言
        assertFalse(validator.isValid(Arrays.asList("a$1", null), context));
        verify(context).disableDefaultConstraintViolation();
        verify(builder).addConstraintViolation();
    }

    private void mockDictData(String... values) {
        List<DictDataRespDTO> dictDatas = new ArrayList<>();
        for (String value : values) {
            dictDatas.add(randomPojo(DictDataRespDTO.class, o -> o.setDictType("animal").setValue(value)));
        }
        when(dictDataApi.getDictDataList(eq("animal"))).thenReturn(dictDatas);
    }

}
