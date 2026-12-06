package cn.iocoder.yudao.framework.common.validation;

import cn.iocoder.yudao.framework.common.enums.CommonStatusEnum;
import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * {@link InEnumCollectionValidator} 的单元测试
 *
 * @author 芋道源码
 */
public class InEnumCollectionValidatorTest {

    @Test
    public void testIsValid_messageUsesCandidates() {
        // 准备参数
        InEnum annotation = mock(InEnum.class);
        doReturn(CommonStatusEnum.class).when(annotation).value();
        InEnumCollectionValidator validator = new InEnumCollectionValidator();
        validator.initialize(annotation);
        // mock 方法
        ConstraintValidatorContext context = mock(ConstraintValidatorContext.class);
        ConstraintValidatorContext.ConstraintViolationBuilder builder =
                mock(ConstraintValidatorContext.ConstraintViolationBuilder.class);
        when(context.getDefaultConstraintMessageTemplate()).thenReturn("必须在指定范围 {value}");
        when(context.buildConstraintViolationWithTemplate("必须在指定范围 [0, 1]")).thenReturn(builder);

        // 调用，并断言：提示语给出合法候选值，而不是请求里的值
        assertFalse(validator.isValid(Arrays.asList(0, 2), context));
        verify(context).disableDefaultConstraintViolation();
        verify(builder).addConstraintViolation();
    }

}
