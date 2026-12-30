package com.campustrade.controller;

import com.campustrade.common.Result;
import com.campustrade.service.CampusEmail;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user/campus")
public class CampusEmailController {
    private final CampusEmail campus;
    public CampusEmailController(CampusEmail campus) { this.campus = campus; }

    public record Request(String email, String code) {}

    @PostMapping("/send")
    public Result<?> send(Authentication auth, @RequestBody Request body, HttpServletRequest request) {
        campus.send((Long)auth.getPrincipal(), body.email(), request.getRemoteAddr());
        return Result.success();
    }

    @PostMapping("/bind")
    public Result<?> bind(Authentication auth, @RequestBody Request body) {
        campus.bind((Long)auth.getPrincipal(), body.email(), body.code());
        return Result.success();
    }
}
