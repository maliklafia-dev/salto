package com.amundi.foa.pretrade.infrastructure.web;

import com.amundi.foa.pretrade.application.InvalidRequestException;
import com.amundi.foa.pretrade.application.NotFoundException;
import com.amundi.foa.pretrade.domain.model.DomainException;
import com.amundi.foa.pretrade.infrastructure.view.Views.ErrorView;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler({InvalidRequestException.class, DomainException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorView businessError(RuntimeException exception) {
        return new ErrorView(exception.getMessage());
    }

    @ExceptionHandler(NotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    ErrorView notFound(NotFoundException exception) {
        return new ErrorView(exception.getMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MissingServletRequestParameterException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ErrorView unreadable(Exception exception) {
        return new ErrorView("Malformed request");
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorView> unexpected(Exception exception) {
        if (exception instanceof ErrorResponse framework) {
            return ResponseEntity.status(framework.getStatusCode()).body(new ErrorView("Request not supported"));
        }
        LOG.error("Unexpected error", exception);
        return ResponseEntity.internalServerError().body(new ErrorView("Unexpected error"));
    }
}
