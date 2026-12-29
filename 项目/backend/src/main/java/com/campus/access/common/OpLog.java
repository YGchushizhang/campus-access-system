package com.campus.access.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OpLog {
    /** 日志类型：QUERY/EXPORT/PERM_CHANGE/SCOPE_CHANGE/RULE_CHANGE/PERSON_IMPORT 等 */
    String type();

    String module();

    String content() default "";
}
