package com.campustrade.common;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(org.springframework.dao.DataAccessException.class)
    public Result<?> databaseError() {
        return Result.error(409, "数据操作失败，请刷新后重试");
    }

    @ExceptionHandler(com.campustrade.service.CampusEmail.Failure.class)
    public Result<?> campusError(com.campustrade.service.CampusEmail.Failure e) {
        return Result.error(e.code, e.getMessage());
    }

    @ExceptionHandler(com.campustrade.service.impl.TransactionServiceImpl.ReservationExpired.class)
    public Result<?> reservationExpired(IllegalStateException e) {
        return Result.error(409, e.getMessage());
    }

    @ExceptionHandler(com.campustrade.service.impl.UserServiceImpl.ContactConflict.class)
    public Result<?> contactConflict(RuntimeException e) {
        return Result.error(409, e.getMessage());
    }

    @ExceptionHandler(RuntimeException.class)
    public Result<?> handleRuntimeException(RuntimeException e) {
        return Result.error(500, e.getMessage());
    }

    @ExceptionHandler(Exception.class)
    public Result<?> handleException(Exception e) {
        return Result.error(500, "服务器处理请求失败");
    }
}
