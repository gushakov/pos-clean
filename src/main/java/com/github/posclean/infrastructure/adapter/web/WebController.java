package com.github.posclean.infrastructure.adapter.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ResponseBody;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Stereotype of a controller in this application: a driving adapter whose handler
 * methods are {@code void}. A handler method calls exactly one interaction of a use case
 * and returns nothing — no view name, no model, no body. The response is written by the
 * presenter the use case calls.
 *
 * <p>{@link ResponseBody} is what makes a {@code void} handler legal for Spring Web MVC:
 * it marks the request as handled, so the {@code DispatcherServlet} neither derives a
 * default view name from the request path nor renders anything itself.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Controller
@ResponseBody
public @interface WebController {
}
