package com.campus.access.aspect;

import com.campus.access.common.BusinessException;
import com.campus.access.common.OpLog;
import com.campus.access.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

@Aspect
@Component
@RequiredArgsConstructor
public class OpLogAspect {

    private final OperationLogService operationLogService;

    @Around("@annotation(opLog)")
    public Object around(ProceedingJoinPoint pjp, OpLog opLog) throws Throwable {
        long start = System.currentTimeMillis();
        try {
            Object result = pjp.proceed();
            operationLogService.log(opLog.type(), opLog.module(), opLog.content(), "SUCCESS",
                    (int) (System.currentTimeMillis() - start));
            return result;
        } catch (BusinessException e) {
            operationLogService.log(opLog.type(), opLog.module(), opLog.content() + "（失败：" + e.getMessage() + "）",
                    "FAIL", (int) (System.currentTimeMillis() - start));
            throw e;
        } catch (Throwable t) {
            operationLogService.log(opLog.type(), opLog.module(), opLog.content() + "（异常）",
                    "FAIL", (int) (System.currentTimeMillis() - start));
            throw t;
        }
    }
}
