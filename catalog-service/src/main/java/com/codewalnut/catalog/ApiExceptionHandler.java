package com.codewalnut.catalog;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps domain exceptions to RFC 7807 bodies. Framework errors (type mismatch, bad JSON) are handled by Spring's ProblemDetail support. */
@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(InvalidSearchException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ProblemDetail invalidSearch(InvalidSearchException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    @ExceptionHandler(CatalogService.ProductNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ProblemDetail notFound(CatalogService.ProductNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
}
